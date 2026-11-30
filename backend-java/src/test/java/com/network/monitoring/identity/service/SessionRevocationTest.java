package com.network.monitoring.identity.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class SessionRevocationTest {
    @Test void revokingUserSessionsInvalidatesCachedTokens() {
        var active = new AtomicBoolean(true);
        var jdbc = mock(JdbcTemplate.class, invocation -> {
            if (invocation.getMethod().getName().equals("query")) return active.get() ? List.of(1) : List.of();
            if (invocation.getMethod().getName().equals("update")) { active.set(false); return 1; }
            return RETURNS_DEFAULTS.answer(invocation);
        });
        var service = new SessionService(jdbc);
        assertTrue(service.isTokenActive("test-token"));
        service.revokeUserSessions(7L);
        assertFalse(service.isTokenActive("test-token"));
    }

    @Test void anotherInstanceSeesRevocationOnItsNextRequest() {
        var active = new AtomicBoolean(true);
        var jdbc = mock(JdbcTemplate.class, invocation -> {
            if (invocation.getMethod().getName().equals("query")) return active.get() ? List.of(1) : List.of();
            if (invocation.getMethod().getName().equals("update")) { active.set(false); return 1; }
            return RETURNS_DEFAULTS.answer(invocation);
        });
        var nodeOne = new SessionService(jdbc);
        var nodeTwo = new SessionService(jdbc);
        assertTrue(nodeTwo.isTokenActive("test-token"));
        nodeOne.revokeUserSessions(7L);
        assertFalse(nodeTwo.isTokenActive("test-token"));
    }

    @Test void inFlightLookupCannotRestoreARevokedSession() throws Exception {
        for (boolean passwordReset : new boolean[] {false, true}) {
            var active = new AtomicBoolean(true);
            var queryStarted = new CountDownLatch(1);
            var releaseQuery = new CountDownLatch(1);
            var jdbc = mock(JdbcTemplate.class, invocation -> {
                if (invocation.getMethod().getName().equals("query")) {
                    boolean snapshot = active.get();
                    if (snapshot) {
                        queryStarted.countDown();
                        if (!releaseQuery.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("test timed out");
                    }
                    return snapshot ? List.of(1) : List.of();
                }
                if (invocation.getMethod().getName().equals("update")) { active.set(false); return 1; }
                return RETURNS_DEFAULTS.answer(invocation);
            });
            var service = new SessionService(jdbc);
            var executor = Executors.newSingleThreadExecutor();
            try {
                var request = executor.submit(() -> service.isTokenActive("test-token"));
                assertTrue(queryStarted.await(5, TimeUnit.SECONDS));
                if (passwordReset) service.revokeUserSessions(7L);
                else service.deleteByToken("test-token");
                releaseQuery.countDown();
                assertFalse(request.get(5, TimeUnit.SECONDS));
                assertFalse(service.isTokenActive("test-token"));
            } finally {
                releaseQuery.countDown();
                executor.shutdownNow();
            }
        }
    }
}
