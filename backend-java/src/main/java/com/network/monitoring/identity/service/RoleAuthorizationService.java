package com.network.monitoring.identity.service;

import com.network.monitoring.identity.entity.User;
import com.network.monitoring.identity.repository.UserRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.security.access.AccessDeniedException;

@Service
public class RoleAuthorizationService {

    private final UserRepository userRepository;

    public RoleAuthorizationService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public Long currentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || authentication.getPrincipal() == null) {
            return null;
        }
        Object principal = authentication.getPrincipal();
        if (principal instanceof Long value) {
            return value;
        }
        try {
            return Long.parseLong(String.valueOf(principal));
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    public void requireSuperAdmin() {
        Long userId = currentUserId();
        if (userId == null) {
            throw new IllegalArgumentException("Authenticated user is required.");
        }
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("Authenticated user was not found."));
        String role = user.getRole();
        if (!"ACTIVE".equalsIgnoreCase(user.getStatus()) || role == null || !"SUPER_ADMIN".equalsIgnoreCase(role.trim())) {
            throw new IllegalArgumentException("Super admin access is required.");
        }
    }

    public boolean isCurrentUserSuperAdmin() {
        Long userId = currentUserId();
        if (userId == null) {
            return false;
        }
        return userRepository.findById(userId)
                .map(user -> {
                    String role = user.getRole();
                    return "ACTIVE".equalsIgnoreCase(user.getStatus()) && role != null && "SUPER_ADMIN".equalsIgnoreCase(role.trim());
                })
                .orElse(false);
    }

    public Long currentUserCompanyIdOrNull() {
        Long userId = currentUserId();
        if (userId == null) {
            return null;
        }
        return userRepository.findById(userId)
                .map(User::getCompanyId)
                .orElse(null);
    }

    public Long effectiveCompanyId(Long requestedCompanyId) {
        if (isCurrentUserSuperAdmin()) {
            return requestedCompanyId;
        }
        Long id = currentUserId();
        User user = id == null ? null : userRepository.findById(id).orElse(null);
        String role = user == null || user.getRole() == null ? "" : user.getRole().trim();
        if (user == null || !"ACTIVE".equalsIgnoreCase(user.getStatus())
                || !("ADMIN".equalsIgnoreCase(role) || "USER".equalsIgnoreCase(role)) || user.getCompanyId() == null) {
            throw new AccessDeniedException("Active company assignment is required.");
        }
        return user.getCompanyId();
    }
}
