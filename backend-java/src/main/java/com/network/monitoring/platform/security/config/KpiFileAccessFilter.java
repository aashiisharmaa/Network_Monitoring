package com.network.monitoring.platform.security.config;

import com.network.monitoring.identity.repository.UserRepository;
import com.network.monitoring.identity.service.RoleAuthorizationService;
import com.network.monitoring.ingestion.repository.UploadHistoryRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Objects;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.filter.OncePerRequestFilter;

/** Checks persisted ownership before reading file-scoped KPI data or predictions. */
public class KpiFileAccessFilter extends OncePerRequestFilter {
    private final RoleAuthorizationService authorization;
    private final UserRepository users;
    private final UploadHistoryRepository uploads;
    private final JdbcTemplate jdbc;

    public KpiFileAccessFilter(RoleAuthorizationService authorization, UserRepository users, UploadHistoryRepository uploads, JdbcTemplate jdbc) {
        this.authorization = authorization;
        this.users = users;
        this.uploads = uploads;
        this.jdbc = jdbc;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) return true;
        String path = requestPath(request);
        if (path.startsWith("/api/v1/")) path = path.substring("/api/v1".length());
        if (path.startsWith("/kpi/dynamic/") || path.startsWith("/site-prediction/")) return false;
        if ("POST".equalsIgnoreCase(request.getMethod()) && (path.equals("/kpi/recommendation/jobs")
                || path.equals("/kpi/recommendation/run") || path.equals("/kpi/recommendation/export")
                || path.equals("/kpi/recommendation/presets"))) return false;
        if ("DELETE".equalsIgnoreCase(request.getMethod()) && path.matches("/upload/uploads/[0-9]+")) return false;
        if ("POST".equalsIgnoreCase(request.getMethod()) && (path.equals("/upload/kpi") || path.equals("/upload/upload"))) return false;
        if (!"GET".equalsIgnoreCase(request.getMethod())) return true;
        return !(path.startsWith("/kpi/") || path.startsWith("/sites/")
                || path.startsWith("/dashboard/")
                || path.equals("/upload/site-data") || path.equals("/upload/alarm-data")
                || path.equals("/upload/network-data"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Long userId = authorization.currentUserId();
        if (userId == null) { response.sendError(401); return; }
        var user = users.findById(userId).orElse(null);
        if (user == null || !"ACTIVE".equalsIgnoreCase(user.getStatus())) { response.sendError(403); return; }
        String role = user.getRole() == null ? "" : user.getRole().trim();
        if (!role.equalsIgnoreCase("SUPER_ADMIN") && !role.equalsIgnoreCase("ADMIN") && !role.equalsIgnoreCase("USER")) {
            response.sendError(403); return;
        }
        boolean superAdmin = role.equalsIgnoreCase("SUPER_ADMIN");
        String path = requestPath(request);
        if (path.startsWith("/api/v1/")) path = path.substring("/api/v1".length());
        if (path.equals("/kpi/recommendation/presets") && !superAdmin) { response.sendError(403); return; }
        String jobFileId = null;
        if ("GET".equalsIgnoreCase(request.getMethod()) && path.matches("/kpi/recommendation/jobs/[0-9]+")) {
            long jobId;
            try { jobId = Long.parseLong(path.substring(path.lastIndexOf('/') + 1)); }
            catch (NumberFormatException ex) { response.sendError(400); return; }
            List<Long> jobFiles = jdbc.queryForList("SELECT fileId FROM recommendation_jobs WHERE id = ?", Long.class, jobId);
            if (jobFiles.isEmpty() || jobFiles.get(0) == null) { response.sendError(403); return; }
            jobFileId = jobFiles.get(0).toString();
        }
        boolean deleteUpload = "DELETE".equalsIgnoreCase(request.getMethod()) && path.matches("/upload/uploads/[0-9]+");
        boolean createOrAppendKpi = "POST".equalsIgnoreCase(request.getMethod())
                && (path.equals("/upload/kpi") || path.equals("/upload/upload"));
        if (deleteUpload && !superAdmin && !role.equalsIgnoreCase("ADMIN")) { response.sendError(403); return; }
        boolean scopedDashboard = path.equals("/dashboard/summary") || path.equals("/dashboard/stats")
                || path.equals("/dashboard/performance") || path.equals("/dashboard/stats/performance");
        if (path.startsWith("/dashboard/") && !scopedDashboard && !superAdmin) { response.sendError(403); return; }
        if (path.endsWith("/upload/network-data") && !superAdmin) { response.sendError(403); return; }
        // An unrelated siteFileId must not authorize an unscoped KPI/dashboard read.
        // Site intelligence is the only protected route that intentionally supports site-only input.
        boolean siteOnlyIntelligence = path.equals("/sites/intelligence") || path.equals("/sites/site-intelligence");
        String primaryFileId = deleteUpload ? path.substring(path.lastIndexOf('/') + 1) : jobFileId != null ? jobFileId : request.getParameter("fileId");
        if (!superAdmin && !createOrAppendKpi && !siteOnlyIntelligence
                && (primaryFileId == null || primaryFileId.isBlank())) { response.sendError(403); return; }
        String[] fileIds = {primaryFileId, request.getParameter("siteFileId"), createOrAppendKpi ? request.getParameter("targetFileId") : null};
        boolean provided = false;
        for (String rawFileId : fileIds) {
            if (rawFileId == null || rawFileId.isBlank()) continue;
            provided = true;
            long fileId;
            try { fileId = Long.parseLong(rawFileId); }
            catch (NumberFormatException ex) { response.sendError(400); return; }
            if (fileId <= 0) { response.sendError(400); return; }
            var upload = uploads.findById(fileId).orElse(null);
            if (upload == null || (!superAdmin
                    && (user.getCompanyId() == null || !Objects.equals(user.getCompanyId(), upload.getCompanyId())))) {
                response.sendError(403); return;
            }
        }
        if (!provided && !superAdmin && !createOrAppendKpi) { response.sendError(403); return; }
        chain.doFilter(request, response);
    }

    private String requestPath(HttpServletRequest request) {
        String servletPath = request.getServletPath();
        return servletPath == null || servletPath.isEmpty()
                ? request.getRequestURI().substring(request.getContextPath().length()) : servletPath;
    }
}
