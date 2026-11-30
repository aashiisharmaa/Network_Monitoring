package com.network.monitoring.identity.security;

import com.auth0.jwt.interfaces.DecodedJWT;
import com.network.monitoring.identity.service.SessionService;
import com.network.monitoring.identity.repository.UserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final SessionService sessionService;
    private final UserRepository users;

    public JwtAuthenticationFilter(JwtService jwtService, SessionService sessionService, UserRepository users) {
        this.jwtService = jwtService;
        this.sessionService = sessionService;
        this.users = users;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return HttpMethod.OPTIONS.matches(request.getMethod())
                // Optional authentication still has to populate the principal on public reads.
                || (isPublicReadOnlyGet(request, path) && request.getHeader("Authorization") == null)
                || path.startsWith("/auth")
                || path.startsWith("/api/v1/auth")
                || path.startsWith("/health")
                || path.startsWith("/api/v1/health")
                || path.startsWith("/swagger-ui")
                || path.startsWith("/v3/api-docs")
                || path.equals("/error");
    }

    private boolean isPublicReadOnlyGet(HttpServletRequest request, String path) {
        if (!HttpMethod.GET.matches(request.getMethod())) {
            return false;
        }

        return path.startsWith("/dashboard")
                || path.startsWith("/api/v1/dashboard")
                || path.startsWith("/kpi")
                || path.startsWith("/api/v1/kpi")
                || path.startsWith("/sites")
                || path.startsWith("/api/v1/sites")
                || path.startsWith("/upload")
                || path.startsWith("/api/v1/upload")
                || path.equals("/companies")
                || path.equals("/api/v1/companies");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String authHeader = request.getHeader("Authorization");
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType("application/json");
            response.getWriter().write("{\"message\":\"Missing or invalid token\"}");
            return;
        }

        String token = authHeader.substring("Bearer ".length()).trim();
        DecodedJWT decoded = jwtService.verifyToken(token);
        if (decoded == null) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType("application/json");
            response.getWriter().write("{\"message\":\"Invalid token\"}");
            return;
        }

        if (!sessionService.isTokenActive(token)) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType("application/json");
            response.getWriter().write("{\"message\":\"Session expired or invalid\"}");
            return;
        }

        Long userId = decoded.getClaim("userId").asLong();
        var user = userId == null ? null : users.findById(userId).orElse(null);
        String role = user == null || user.getRole() == null ? "" : user.getRole().trim();
        if (user == null || !"ACTIVE".equalsIgnoreCase(user.getStatus())
                || !("SUPER_ADMIN".equalsIgnoreCase(role) || "ADMIN".equalsIgnoreCase(role) || "USER".equalsIgnoreCase(role))) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType("application/json");
            response.getWriter().write("{\"message\":\"Account inactive or role unassigned\"}");
            return;
        }
        request.setAttribute("userId", userId);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(userId, null, List.of())
        );
        filterChain.doFilter(request, response);
    }
}
