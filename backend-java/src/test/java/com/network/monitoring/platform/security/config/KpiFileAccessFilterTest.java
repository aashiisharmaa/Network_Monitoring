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
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.List;

class KpiFileAccessFilterTest {
    private final RoleAuthorizationService auth = mock(RoleAuthorizationService.class);
    private final UserRepository users = mock(UserRepository.class);
    private final UploadHistoryRepository uploads = mock(UploadHistoryRepository.class);
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final KpiFileAccessFilter filter = new KpiFileAccessFilter(auth, users, uploads, jdbc);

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
    @Test void taPreviewRejectsForeignFileOnPost() throws Exception {
        actor("ADMIN", 1L, "ACTIVE"); file(106, 1L); file(99, 2L);
        var request = new MockHttpServletRequest("POST", "/api/v1/site-prediction/ta-preview");
        request.addParameter("fileId", "99");
        var response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        assertEquals(403, response.getStatus());
    }
    @Test void superAdminMayAccessGlobalFileButBlockedUserCannot() throws Exception {
        actor("SUPER_ADMIN", null, "ACTIVE"); file(99, null);
        assertEquals(200, check("/api/v1/site-prediction/summary", "99"));
        actor("SUPER_ADMIN", null, "BLOCKED");
        assertEquals(403, check("/api/v1/site-prediction/summary", "99"));
    }

    @Test void legacyFileReadsRejectForeignAndUnscopedRequests() throws Exception {
        actor("ADMIN", 1L, "ACTIVE"); file(106, 1L); file(99, null);
        for (String path : new String[]{"/api/v1/kpi/all", "/api/v1/kpi/available-metrics", "/api/v1/sites/summary", "/api/v1/upload/site-data", "/api/v1/upload/alarm-data", "/api/v1/dashboard/summary"}) {
            assertEquals(403, check(path, "99"), path);
            assertEquals(200, check(path, "106"), path);
            assertEquals(403, check(path, null), path);
        }
        assertEquals(403, check("/api/v1/upload/network-data", "106"));
        assertEquals(403, check("/api/v1/dashboard/stats/cells", "106"));
    }

    @Test void deleteRequiresAdminAndOwnUpload() throws Exception {
        actor("ADMIN", 1L, "ACTIVE"); file(106, 1L); file(99, null);
        var response = new MockHttpServletResponse();
        filter.doFilter(new MockHttpServletRequest("DELETE", "/api/v1/upload/uploads/99"), response, new MockFilterChain());
        assertEquals(403, response.getStatus());
        actor("USER", 1L, "ACTIVE");
        response = new MockHttpServletResponse();
        filter.doFilter(new MockHttpServletRequest("DELETE", "/api/v1/upload/uploads/106"), response, new MockFilterChain());
        assertEquals(403, response.getStatus());
        actor("ADMIN", 1L, "ACTIVE");
        response = new MockHttpServletResponse();
        filter.doFilter(new MockHttpServletRequest("DELETE", "/api/v1/upload/uploads/106"), response, new MockFilterChain());
        assertEquals(200, response.getStatus());
    }

    @Test void intelligenceChecksBothInputs() throws Exception {
        actor("ADMIN", 1L, "ACTIVE"); file(106, 1L); file(99, null);
        var req = new MockHttpServletRequest("GET", "/api/v1/sites/intelligence");
        req.addParameter("fileId", "106"); req.addParameter("siteFileId", "99");
        var res = new MockHttpServletResponse();
        filter.doFilter(req, res, new MockFilterChain());
        assertEquals(403, res.getStatus());
    }

    @Test void siteFileParameterCannotAuthorizeUnscopedKpiOrDashboard() throws Exception {
        actor("ADMIN", 1L, "ACTIVE"); file(106, 1L);
        for (String path : new String[]{"/api/v1/kpi/all", "/api/v1/kpi/available-metrics", "/api/v1/dashboard/summary", "/api/v1/upload/alarm-data"}) {
            var request = new MockHttpServletRequest("GET", path);
            request.addParameter("siteFileId", "106");
            var response = new MockHttpServletResponse();
            filter.doFilter(request, response, new MockFilterChain());
            assertEquals(403, response.getStatus(), path);
        }
        for (String path : new String[]{"/api/v1/sites/intelligence", "/api/v1/sites/site-intelligence"}) {
            var request = new MockHttpServletRequest("GET", path);
            request.addParameter("siteFileId", "106");
            var response = new MockHttpServletResponse();
            filter.doFilter(request, response, new MockFilterChain());
            assertEquals(200, response.getStatus(), path);
        }
    }

    @Test void uploadingCannotTargetAnotherCompanyDataset() throws Exception {
        actor("ADMIN", 1L, "ACTIVE"); file(106, 1L); file(99, null);
        var foreign = new MockHttpServletRequest("POST", "/api/v1/upload/kpi");
        foreign.addParameter("targetFileId", "99");
        var denied = new MockHttpServletResponse();
        filter.doFilter(foreign, denied, new MockFilterChain());
        assertEquals(403, denied.getStatus());
        var own = new MockHttpServletRequest("POST", "/api/v1/upload/kpi");
        own.addParameter("targetFileId", "106");
        var allowed = new MockHttpServletResponse();
        filter.doFilter(own, allowed, new MockFilterChain());
        assertEquals(200, allowed.getStatus());
        var fresh = new MockHttpServletRequest("POST", "/api/v1/upload/kpi");
        var freshResponse = new MockHttpServletResponse();
        filter.doFilter(fresh, freshResponse, new MockFilterChain());
        assertEquals(200, freshResponse.getStatus());
    }

    @Test void rcaJobsUsePersistedFileNotCallerSuppliedFile() throws Exception {
        actor("ADMIN", 1L, "ACTIVE"); file(106, 1L); file(99, null);
        when(jdbc.queryForList(anyString(), eq(Long.class), eq(8L))).thenReturn(List.of(106L));
        when(jdbc.queryForList(anyString(), eq(Long.class), eq(9L))).thenReturn(List.of(99L));
        assertEquals(200, check("/api/v1/kpi/recommendation/jobs/8", null));
        assertEquals(403, check("/api/v1/kpi/recommendation/jobs/9", "106"));
        var foreign = new MockHttpServletRequest("POST", "/api/v1/kpi/recommendation/jobs");
        foreign.addParameter("fileId", "99");
        var denied = new MockHttpServletResponse();
        filter.doFilter(foreign, denied, new MockFilterChain());
        assertEquals(403, denied.getStatus());
        var own = new MockHttpServletRequest("POST", "/api/v1/kpi/recommendation/run");
        own.addParameter("fileId", "106");
        var allowed = new MockHttpServletResponse();
        filter.doFilter(own, allowed, new MockFilterChain());
        assertEquals(200, allowed.getStatus());
    }
}
