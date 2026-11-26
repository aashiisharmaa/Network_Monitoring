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
import org.springframework.web.filter.OncePerRequestFilter;

/** Checks persisted ownership before reading file-scoped KPI data or predictions. */
public class KpiFileAccessFilter extends OncePerRequestFilter {
    private final RoleAuthorizationService authorization;
    private final UserRepository users;
    private final UploadHistoryRepository uploads;

    public KpiFileAccessFilter(RoleAuthorizationService authorization, UserRepository users, UploadHistoryRepository uploads) {
        this.authorization = authorization;
        this.users = users;
        this.uploads = uploads;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) return true;
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return !(path.startsWith("/kpi/dynamic/") || path.startsWith("/api/v1/kpi/dynamic/")
                || path.startsWith("/site-prediction/") || path.startsWith("/api/v1/site-prediction/"));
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
        String rawFileId = request.getParameter("fileId");
        if (rawFileId == null || rawFileId.isBlank()) { response.sendError(400); return; }
        long fileId;
        try { fileId = Long.parseLong(rawFileId); }
        catch (NumberFormatException ex) { response.sendError(400); return; }
        if (fileId <= 0) { response.sendError(400); return; }
        var upload = uploads.findById(fileId).orElse(null);
        if (upload == null || (!role.equalsIgnoreCase("SUPER_ADMIN")
                && (user.getCompanyId() == null || !Objects.equals(user.getCompanyId(), upload.getCompanyId())))) {
            response.sendError(403); return;
        }
        chain.doFilter(request, response);
    }
}
