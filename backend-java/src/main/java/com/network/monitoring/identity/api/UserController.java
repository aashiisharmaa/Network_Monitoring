package com.network.monitoring.identity.api;

import com.network.monitoring.identity.service.UserManagementService;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping({"/users", "/api/v1/users"})
public class UserController {

    private final UserManagementService userManagementService;

    public UserController(UserManagementService userManagementService) {
        this.userManagementService = userManagementService;
    }

    @GetMapping
    public ResponseEntity<Map<String, Object>> listUsers() {
        try {
            return ok("Users retrieved successfully.", userManagementService.listUsers());
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.status(403).body(errorResponse(ex.getMessage()));
        }
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> createUser(@RequestBody Map<String, Object> body) {
        try {
            return ok("Account created successfully.", userManagementService.createUser(body));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(errorResponse(ex.getMessage()));
        } catch (IllegalStateException ex) {
            return ResponseEntity.status(409).body(errorResponse(ex.getMessage()));
        }
    }

    @PostMapping("/{id}/reset-password")
    public ResponseEntity<Map<String, Object>> resetPassword(@PathVariable("id") long id, @RequestBody Map<String, Object> body) {
        try {
            roleCheckAndReset(id, body);
            return ok("Password updated. Existing sessions were revoked.", null);
        } catch (org.springframework.security.access.AccessDeniedException ex) {
            return ResponseEntity.status(403).body(errorResponse("Super admin access is required."));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(errorResponse(ex.getMessage()));
        }
    }

    private void roleCheckAndReset(long id, Map<String, Object> body) {
        userManagementService.resetPassword(id, body == null || body.get("password") == null ? null : String.valueOf(body.get("password")));
    }

    private ResponseEntity<Map<String, Object>> ok(String message, Object data) {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("success", true);
        response.put("message", message);
        response.put("data", data);
        return ResponseEntity.ok(response);
    }

    private Map<String, Object> errorResponse(String message) {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("success", false);
        response.put("message", message);
        return response;
    }
}
