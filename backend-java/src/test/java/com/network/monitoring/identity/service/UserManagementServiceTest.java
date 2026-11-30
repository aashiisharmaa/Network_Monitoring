package com.network.monitoring.identity.service;
import com.network.monitoring.identity.entity.User;
import com.network.monitoring.identity.repository.UserRepository;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class UserManagementServiceTest {
    @Test void applicationReadyDoesNotCreateOrResetAdministrator() {
        var users=mock(UserRepository.class);
        var service=new UserManagementService(users,new BCryptPasswordEncoder(4),mock(RoleAuthorizationService.class),mock(SessionService.class));
        try (var context=new org.springframework.context.annotation.AnnotationConfigApplicationContext()) {
            context.registerBean(UserManagementService.class, () -> service);
            context.refresh();
            context.publishEvent(new org.springframework.boot.context.event.ApplicationReadyEvent(
                    new org.springframework.boot.SpringApplication(), new String[0], context, java.time.Duration.ZERO));
            verifyNoInteractions(users);
        }
    }
    @Test void administratorCanCreateCompanyScopedAdminWithHashedPassword() {
        var users=mock(UserRepository.class);var actor=mock(RoleAuthorizationService.class);
        when(users.findByEmail(anyString())).thenReturn(Optional.empty());
        when(users.save(any())).thenAnswer(call->{User u=call.getArgument(0);u.setId(99L);return u;});
        var service=new UserManagementService(users,new BCryptPasswordEncoder(4),actor,mock(SessionService.class));
        var result=service.createUser(Map.of("email","demo@example.test","password","TestOnly@123","role","ADMIN","companyId",7L));
        assertEquals("ADMIN",result.get("role"));assertEquals(7L,result.get("companyId"));assertEquals("ACTIVE",result.get("status"));
        var captor=org.mockito.ArgumentCaptor.forClass(User.class);verify(users).save(captor.capture());
        assertNotEquals("TestOnly@123",captor.getValue().getPassword());verify(actor).requireSuperAdmin();
    }
    @Test void invalidRoleAndUnauthorizedActorCannotCreateAccounts() {
        var users=mock(UserRepository.class);var actor=mock(RoleAuthorizationService.class);
        var service=new UserManagementService(users,new BCryptPasswordEncoder(4),actor,mock(SessionService.class));
        assertThrows(IllegalArgumentException.class,()->service.createUser(Map.of("email","demo@example.test","password","TestOnly@123","role","ROOT")));
        doThrow(new IllegalArgumentException("Forbidden")).when(actor).requireSuperAdmin();
        assertThrows(IllegalArgumentException.class,()->service.createUser(Map.of("email","demo@example.test","password","TestOnly@123","role","ADMIN")));
        verify(users,never()).save(any());
    }
    @Test void unassignedRolesAndStatusesAreNotDisplayedAsActiveUsers() {
        var users=mock(UserRepository.class);var actor=mock(RoleAuthorizationService.class);
        var unassigned=new User();unassigned.setId(4L);unassigned.setEmail("unassigned@example.test");unassigned.setRole(null);unassigned.setStatus(null);
        when(users.findAll()).thenReturn(java.util.List.of(unassigned));
        var service=new UserManagementService(users,new BCryptPasswordEncoder(4),actor,mock(SessionService.class));
        var item=service.listUsers().get(0);
        assertEquals("UNASSIGNED",item.get("role"));assertEquals("UNASSIGNED",item.get("status"));
    }
    @Test void superAdminCanRotatePasswordAndRevokeExistingSessions() {
        var users=mock(UserRepository.class);var actor=mock(RoleAuthorizationService.class);var sessions=mock(SessionService.class);
        var user=new User();user.setId(4L);user.setPassword("old");when(users.findById(4L)).thenReturn(Optional.of(user));
        var encoder=new BCryptPasswordEncoder(4);var service=new UserManagementService(users,encoder,actor,sessions);
        service.resetPassword(4L,"TestOnly@123");
        assertTrue(encoder.matches("TestOnly@123",user.getPassword()));verify(users).save(user);verify(sessions).revokeUserSessions(4L);
    }
    @Test void unauthorizedOrWeakPasswordCannotChangeAccount() {
        var users=mock(UserRepository.class);var actor=mock(RoleAuthorizationService.class);var sessions=mock(SessionService.class);
        var service=new UserManagementService(users,new BCryptPasswordEncoder(4),actor,sessions);
        assertThrows(IllegalArgumentException.class,()->service.resetPassword(4L,"weak"));
        doThrow(new IllegalArgumentException("Forbidden")).when(actor).requireSuperAdmin();
        assertThrows(org.springframework.security.access.AccessDeniedException.class,()->service.resetPassword(4L,"TestOnly@123"));
        verifyNoInteractions(users,sessions);
    }
}
