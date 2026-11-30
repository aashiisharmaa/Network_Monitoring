package com.network.monitoring.identity.service;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;

/** Opt-in integration test; only the disposable local project fixture is accepted. */
@EnabledIfEnvironmentVariable(named = "KPI_TEST_DB_URL", matches = ".+")
class SessionRevocationMysqlTest {
    @Test void committedRevocationIsVisibleAcrossIndependentServices() {
        String url = System.getenv("KPI_TEST_DB_URL");
        if (!url.matches("jdbc:mysql://127\\.0\\.0\\.1:13316/kpi_project_test(?:\\?.*)?"))
            throw new IllegalStateException("Disposable project database is required.");
        var sourceOne = new DriverManagerDataSource(url, System.getenv("KPI_TEST_DB_USER"), System.getenv("KPI_TEST_DB_PASSWORD"));
        var sourceTwo = new DriverManagerDataSource(url, System.getenv("KPI_TEST_DB_USER"), System.getenv("KPI_TEST_DB_PASSWORD"));
        var one = new JdbcTemplate(sourceOne);
        var nodeOne = new SessionService(one);
        var nodeTwo = new SessionService(new JdbcTemplate(sourceTwo));
        String suffix = UUID.randomUUID().toString();
        String email = "session-" + suffix + "@example.test";
        String token = "synthetic-session-" + suffix;
        one.update("INSERT INTO `user` (`email`,`password`,`role`,`status`) VALUES (?, ?, 'USER', 'ACTIVE')", email, "test-only");
        Long userId = one.queryForObject("SELECT id FROM `user` WHERE email=?", Long.class, email);
        assertNotNull(userId);
        try {
            one.update("INSERT INTO `session` (`token`,`userId`,`createdAt`,`expiresAt`) VALUES (?,?,UTC_TIMESTAMP(),DATE_ADD(UTC_TIMESTAMP(), INTERVAL 1 HOUR))", token, userId);
            assertTrue(nodeTwo.isTokenActive(token));
            var transaction = new TransactionTemplate(new DataSourceTransactionManager(sourceOne));
            transaction.executeWithoutResult(status -> nodeOne.revokeUserSessions(userId));
            assertFalse(nodeTwo.isTokenActive(token));
        } finally {
            one.update("DELETE FROM `session` WHERE `userId`=?", userId);
            one.update("DELETE FROM `user` WHERE id=?", userId);
        }
    }
}
