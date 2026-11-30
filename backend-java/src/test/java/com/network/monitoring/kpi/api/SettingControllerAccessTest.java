package com.network.monitoring.kpi.api;

import com.network.monitoring.identity.entity.User;
import com.network.monitoring.identity.repository.UserRepository;
import com.network.monitoring.identity.service.RoleAuthorizationService;
import com.network.monitoring.ingestion.entity.UploadHistory;
import com.network.monitoring.ingestion.repository.UploadHistoryRepository;
import com.network.monitoring.kpi.service.SettingService;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class SettingControllerAccessTest {
    @Test void usersCanReadTheirOwnSettingsButCannotReadForeignOrWrite() {
        var settings = mock(SettingService.class);
        var authorization = mock(RoleAuthorizationService.class);
        var users = mock(UserRepository.class);
        var uploads = mock(UploadHistoryRepository.class);
        var user = new User(); user.setRole("USER"); user.setStatus("ACTIVE"); user.setCompanyId(10L);
        var own = new UploadHistory(); own.setCompanyId(10L);
        var foreign = new UploadHistory(); foreign.setCompanyId(20L);
        when(authorization.currentUserId()).thenReturn(1L);
        when(users.findById(1L)).thenReturn(Optional.of(user));
        when(uploads.findById(100L)).thenReturn(Optional.of(own));
        when(uploads.findById(200L)).thenReturn(Optional.of(foreign));
        when(settings.getSettings(any())).thenReturn(Map.of("value", 1));
        var controller = new SettingController(settings, authorization, users, uploads);
        assertEquals(200, controller.getSettings(100L).getStatusCode().value());
        assertEquals(200, controller.getSettings(null).getStatusCode().value());
        assertEquals(403, controller.getSettings(200L).getStatusCode().value());
        assertEquals(403, controller.updateSettings(100L, Map.of("value", 1)).getStatusCode().value());
        verify(settings, never()).getSettings(200L);
        verify(settings, never()).updateSettings(any(), anyMap());
        when(settings.getSettings(100L)).thenThrow(new IllegalStateException("internal database detail"));
        var error = controller.getSettings(100L);
        assertEquals(500, error.getStatusCode().value());
        assertEquals("Threshold retrieval failed.", error.getBody().get("message"));
    }

    @Test void companyAdminsCanWriteOnlyTheirOwnFileAndSuperAdminsCanWriteGlobal() {
        var settings = mock(SettingService.class);
        var authorization = mock(RoleAuthorizationService.class);
        var users = mock(UserRepository.class);
        var uploads = mock(UploadHistoryRepository.class);
        var user = new User(); user.setRole("ADMIN"); user.setStatus("ACTIVE"); user.setCompanyId(10L);
        var own = new UploadHistory(); own.setCompanyId(10L);
        var foreign = new UploadHistory(); foreign.setCompanyId(20L);
        when(authorization.currentUserId()).thenReturn(1L);
        when(users.findById(1L)).thenReturn(Optional.of(user));
        when(uploads.findById(100L)).thenReturn(Optional.of(own));
        when(uploads.findById(200L)).thenReturn(Optional.of(foreign));
        when(settings.updateSettings(any(), anyMap())).thenReturn(Map.of("value", 1));
        var controller = new SettingController(settings, authorization, users, uploads);
        assertEquals(200, controller.updateSettings(100L, Map.of("value", 1)).getStatusCode().value());
        assertEquals(403, controller.updateSettings(null, Map.of("fileId", 200, "value", 1)).getStatusCode().value());
        assertEquals(403, controller.updateSettings(null, Map.of("value", 1)).getStatusCode().value());
        assertEquals(400, controller.updateSettings(100L, Map.of("fileId", 200, "value", 1)).getStatusCode().value());
        verify(settings, never()).updateSettings(eq(200L), anyMap());
        user.setRole("SUPER_ADMIN");
        assertEquals(200, controller.updateSettings(null, Map.of("value", 1)).getStatusCode().value());
        user.setStatus("BLOCKED");
        assertEquals(403, controller.getSettings(100L).getStatusCode().value());
    }
}
