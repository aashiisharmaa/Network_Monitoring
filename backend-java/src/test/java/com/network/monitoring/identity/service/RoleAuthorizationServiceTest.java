package com.network.monitoring.identity.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.network.monitoring.identity.entity.User;
import com.network.monitoring.identity.repository.UserRepository;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

class RoleAuthorizationServiceTest {
    private final UserRepository users = mock(UserRepository.class);
    private final RoleAuthorizationService service = new RoleAuthorizationService(users);
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    @Test void blankOrInactiveRolesAreNeverSuperAdmin() {
        var user = new User(); user.setId(5L); user.setRole(null); user.setStatus("ACTIVE");
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(5L, null));
        when(users.findById(5L)).thenReturn(Optional.of(user));
        assertFalse(service.isCurrentUserSuperAdmin());
        assertThrows(IllegalArgumentException.class, service::requireSuperAdmin);
        assertThrows(AccessDeniedException.class, () -> service.effectiveCompanyId(null));
        user.setRole("SUPER_ADMIN"); user.setStatus("BLOCKED");
        assertFalse(service.isCurrentUserSuperAdmin());
        assertThrows(IllegalArgumentException.class, service::requireSuperAdmin);
    }

    @Test void companyUsersCannotChooseAnotherCompany() {
        var user = new User(); user.setId(5L); user.setRole("ADMIN"); user.setStatus("ACTIVE"); user.setCompanyId(1L);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(5L, null));
        when(users.findById(5L)).thenReturn(Optional.of(user));
        assertEquals(1L, service.effectiveCompanyId(2L));
        user.setCompanyId(null);
        assertThrows(AccessDeniedException.class, () -> service.effectiveCompanyId(null));
    }
}
