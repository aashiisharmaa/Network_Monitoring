package com.network.monitoring.identity.service;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class SessionService {

    private static final Logger log = LoggerFactory.getLogger(SessionService.class);
    private final JdbcTemplate jdbcTemplate;
    private final AtomicLong revocationGeneration = new AtomicLong();

    public SessionService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void ensureIndexes() {
        if (!sessionTableExists()) {
            log.warn("Skipping session index setup because session table does not exist yet.");
            return;
        }
        addIndexIfMissing("idx_session_token", "CREATE INDEX `idx_session_token` ON `session` (`token`(191))");
        addIndexIfMissing("idx_session_expires", "CREATE INDEX `idx_session_expires` ON `session` (`expiresAt`)");
        cleanupExpiredSessions();
    }

    public boolean isTokenActive(String token) {
        if (token == null || token.isBlank()) {
            return false;
        }
        for (int attempt = 0; attempt < 3; attempt++) {
            long generation = revocationGeneration.get();
            // Always consult shared session storage. A per-instance active-token cache
            // would keep accepting sessions revoked by a different application node.
            List<Integer> rows = jdbcTemplate.query("""
                SELECT 1
                FROM `session`
                WHERE `token` = ? AND `expiresAt` > ?
                LIMIT 1
                """, (rs, rowNum) -> rs.getInt(1), token, Timestamp.valueOf(LocalDateTime.now(ZoneOffset.UTC)));
            if (generation == revocationGeneration.get()) return !rows.isEmpty();
        }
        // Under sustained concurrent invalidation, do not accept an uncertain session.
        return false;
    }

    public void deleteByToken(String token) {
        if (token == null || token.isBlank()) {
            return;
        }
        jdbcTemplate.update("DELETE FROM `session` WHERE `token` = ?", token);
        invalidateSessions();
    }

    public void revokeUserSessions(long userId) {
        jdbcTemplate.update("DELETE FROM `session` WHERE `userId` = ?", userId);
        invalidateSessions();
    }

    private void invalidateSessions() {
        revocationGeneration.incrementAndGet();
        // A lookup can overlap a transaction before its deletion becomes visible.
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCompletion(int status) {
                    revocationGeneration.incrementAndGet();
                }
            });
        }
    }

    @Scheduled(cron = "0 10 2 * * *")
    public void cleanupExpiredSessions() {
        if (!sessionTableExists()) {
            return;
        }
        jdbcTemplate.update("DELETE FROM `session` WHERE `expiresAt` <= ?",
                Timestamp.valueOf(LocalDateTime.now(ZoneOffset.UTC)));
    }

    private boolean sessionTableExists() {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM INFORMATION_SCHEMA.TABLES
                WHERE TABLE_SCHEMA = DATABASE()
                  AND TABLE_NAME = 'session'
                """, Integer.class);
        return count != null && count > 0;
    }

    private void addIndexIfMissing(String indexName, String ddl) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM INFORMATION_SCHEMA.STATISTICS
                WHERE TABLE_SCHEMA = DATABASE()
                  AND TABLE_NAME = 'session'
                  AND INDEX_NAME = ?
                """, Integer.class, indexName);
        if (count == null || count == 0) {
            jdbcTemplate.execute(ddl);
        }
    }

}
