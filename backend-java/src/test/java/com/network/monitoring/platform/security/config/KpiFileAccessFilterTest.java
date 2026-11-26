package com.network.monitoring.platform.security.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;
import com.network.monitoring.identity.entity.User;
import com.network.monitoring.identity.repository.UserRepository;
import com.network.monitoring.identity.service.RoleAuthorizationService;
import com.network.monitoring.ingestion.entity.UploadHistory;
import com.network.monitoring.ingestion.repository.UploadHistoryRepository;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class KpiFileAccessFilterTest {
    private final RoleAuthorizationService auth = mock(RoleAuthorizationService.class);
    private final UserRepository users = mock(UserRepository.class);
    private final UploadHistoryRepository uploads = mock(UploadHistoryRepository.class);
    private final KpiFileAccessFilter filter = new KpiFileAccessFilter(auth, users, uploads);

    private int check(String path, String file) throws Exception {
        var req = new MockHttpServletRequest("GET", path);
        if (file != null) req.addParameter("fileId", file);
        var res = new MockHttpServletResponse();
        filter.doFilter(req, res, new MockFilterChain());
        return res.getStatus();
    }
    private void actor(String role, Long company, String status) {
        var user = new User(); user.setRole(role); user.setCompanyId(company); user.setStatus(status);
        when(auth.currentUserId()).thenReturn(1L);
        when(users.findById(1L)).thenReturn(Optional.of(user));
    }
    private void file(long id, Long company) {
        var item = new UploadHistory(); item.setId(id); item.setCompanyId(company);
        when(uploads.findById(id)).thenReturn(Optional.of(item));
    }
    @Test void anonymousIsDenied() throws Exception {
        when(auth.currentUserId()).thenReturn(null);
        assertEquals(401, check("/api/v1/kpi/dynamic/summary", "99"));
    }
    @Test void companyUserCanOnlyAccessOwnFileAcrossBothPaths() throws Exception {
        actor("ADMIN", 1L, "ACTIVE"); file(106, 1L); file(99, null);
        assertEquals(200, check("/api/v1/kpi/dynamic/summary", "106"));
        assertEquals(403, check("/api/v1/kpi/dynamic/summary", "99"));
        assertEquals(403, check("/api/v1/site-prediction/summary", "99"));
        assertEquals(400, check("/api/v1/kpi/dynamic/summary", "invalid"));
    }
    @Test void superAdminMayAccessGlobalFileButBlockedUserCannot() throws Exception {
        actor("SUPER_ADMIN", null, "ACTIVE"); file(99, null);
        assertEquals(200, check("/api/v1/site-prediction/summary", "99"));
        actor("SUPER_ADMIN", null, "BLOCKED");
        assertEquals(403, check("/api/v1/site-prediction/summary", "99"));
    }
}
