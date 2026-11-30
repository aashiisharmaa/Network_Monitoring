package com.network.monitoring.ingestion.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import com.network.monitoring.identity.entity.User;
import com.network.monitoring.identity.repository.UserRepository;
import com.network.monitoring.identity.service.RoleAuthorizationService;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.security.access.AccessDeniedException;
import java.nio.file.Path;

class UploadJobAccessTest {
    @TempDir Path directory;
    @Test void foreignLegacyAndOtherUsersRetryAreDeniedBeforeJobRuns() {
        var jdbc = mock(JdbcTemplate.class);
        var authorization = mock(RoleAuthorizationService.class);
        var users = mock(UserRepository.class);
        var user = new User(); user.setId(7L); user.setCompanyId(1L); user.setRole("USER"); user.setStatus("ACTIVE");
        when(authorization.currentUserId()).thenReturn(7L);
        when(users.findById(7L)).thenReturn(Optional.of(user));
        var service = new UploadJobService(jdbc, mock(UploadService.class), mock(ObjectProvider.class), authorization, users, directory.toString(), 30);
        when(jdbc.queryForList(anyString(), eq(20L))).thenReturn(List.of(Map.of("ownerUserId", 8L, "ownerCompanyId", 2L)));
        when(jdbc.queryForList(anyString(), eq(21L))).thenReturn(List.of(Map.of("ownerUserId", 8L, "ownerCompanyId", 1L)));
        when(jdbc.queryForList(anyString(), eq(22L))).thenReturn(List.of(Map.of()));
        assertThrows(AccessDeniedException.class, () -> service.getJob(20L));
        assertThrows(AccessDeniedException.class, () -> service.retryJob(20L));
        assertThrows(AccessDeniedException.class, () -> service.retryJob(21L));
        assertThrows(AccessDeniedException.class, () -> service.getJob(22L));
        verify(jdbc, never()).update(contains("SET `status`"), any(Object[].class));
    }

    @Test void ownerCanReadOwnJobAndListIsScopedToCompany() {
        var jdbc = mock(JdbcTemplate.class);
        var authorization = mock(RoleAuthorizationService.class);
        var users = mock(UserRepository.class);
        var user = new User(); user.setId(7L); user.setCompanyId(1L); user.setRole("USER"); user.setStatus("ACTIVE");
        when(authorization.currentUserId()).thenReturn(7L);
        when(users.findById(7L)).thenReturn(Optional.of(user));
        when(jdbc.queryForList(anyString(), eq(23L))).thenReturn(List.of(Map.of("ownerUserId", 7L, "ownerCompanyId", 1L)));
        when(jdbc.query(anyString(), org.mockito.ArgumentMatchers.<RowMapper<Map<String, Object>>>any(), eq(23L)))
                .thenReturn(List.of(Map.of("jobId", 23L)));
        var service = new UploadJobService(jdbc, mock(UploadService.class), mock(ObjectProvider.class), authorization, users, directory.toString(), 30);
        assertEquals(23L, ((Map<?, ?>) service.getJob(23L).get("data")).get("jobId"));
        service.listJobs(20);
        verify(jdbc).query(contains("WHERE `ownerCompanyId` = ?"), org.mockito.ArgumentMatchers.<RowMapper<Map<String, Object>>>any(), eq(1L), eq(20));
    }
}
