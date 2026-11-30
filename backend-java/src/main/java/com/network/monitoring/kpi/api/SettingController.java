package com.network.monitoring.kpi.api;

import com.network.monitoring.kpi.service.SettingService;
import com.network.monitoring.identity.repository.UserRepository;
import com.network.monitoring.identity.service.RoleAuthorizationService;
import com.network.monitoring.ingestion.repository.UploadHistoryRepository;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import org.springframework.security.access.AccessDeniedException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping({"/setting", "/api/v1/setting"})
public class SettingController {
    private static final Logger log = LoggerFactory.getLogger(SettingController.class);

    private final SettingService settingService;
    private final RoleAuthorizationService authorization;
    private final UserRepository users;
    private final UploadHistoryRepository uploads;

    public SettingController(SettingService settingService, RoleAuthorizationService authorization,
                             UserRepository users, UploadHistoryRepository uploads) {
        this.settingService = settingService;
        this.authorization = authorization;
        this.users = users;
        this.uploads = uploads;
    }

    @GetMapping("/getsettings")
    public ResponseEntity<Map<String, Object>> getSettings(
            @RequestParam(value = "fileId", required = false) Long fileId) {
        try {
            checkScope(fileId, false);
            return ResponseEntity.ok(response("Threshold retrieved successfully", true, settingService.getSettings(fileId)));
        } catch (AccessDeniedException ex) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(response("Threshold access denied.", false, null));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(response(ex.getMessage(), false, null));
        } catch (NoSuchElementException ex) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(response(ex.getMessage(), false, null));
        } catch (Exception ex) {
            log.error("Threshold retrieval failed", ex);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response("Threshold retrieval failed.", false, null));
        }
    }

    @PostMapping("/updateSetting")
    public ResponseEntity<Map<String, Object>> updateSettings(
            @RequestParam(value = "fileId", required = false) Long fileId,
            @RequestBody Map<String, Object> body) {
        try {
            Long scopedFileId = resolveScopedFileId(fileId, body);
            checkScope(scopedFileId, true);
            return ResponseEntity.ok(response("Threshold updated successfully", true, settingService.updateSettings(scopedFileId, body)));
        } catch (AccessDeniedException ex) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(response("Threshold access denied.", false, null));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(response(ex.getMessage(), false, null));
        } catch (NoSuchElementException ex) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(response(ex.getMessage(), false, null));
        } catch (Exception ex) {
            log.error("Threshold update failed", ex);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response("Threshold update failed.", false, null));
        }
    }

    @PostMapping("/thresholds/export")
    public ResponseEntity<?> exportThresholdWorkbook(
            @RequestBody Map<String, Object> body) {
        try {
            @SuppressWarnings("unchecked")
            Map<String, Number> thresholds = (Map<String, Number>) body.get("thresholds");
            @SuppressWarnings("unchecked")
            Map<String, String> operators = (Map<String, String>) body.get("operators");
            String scopeFileId = body.getOrDefault("scopeFileId", "global").toString();
            if (thresholds == null || thresholds.isEmpty()) {
                return ResponseEntity.badRequest().body(response("No valid thresholds provided for export.", false, null));
            }
            byte[] payload = settingService.exportThresholdWorkbook(thresholds == null ? Map.of() : thresholds,
                    operators == null ? Map.of() : operators,
                    scopeFileId);
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
            String timestamp = Instant.now().toString().replace(":", "-").replace(".", "-");
            String scopeSuffix = scopeFileId == null || scopeFileId.isBlank() ? "global" : "file_" + scopeFileId;
            headers.set(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"dashboard_thresholds_" + scopeSuffix + "_" + timestamp + ".xlsx\"");
            return new ResponseEntity<>(payload, headers, HttpStatus.OK);
        } catch (Exception ex) {
            log.error("Threshold export failed", ex);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response("Threshold export failed.", false, null));
        }
    }

    @PostMapping(value = "/thresholds/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Map<String, Object>> importThresholdWorkbook(
            @RequestParam("file") MultipartFile file) {
        try {
            return ResponseEntity.ok(response("Threshold file parsed successfully.", true, settingService.importThresholdWorkbook(file)));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(response(ex.getMessage(), false, null));
        } catch (Exception ex) {
            log.error("Threshold import failed", ex);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response("Threshold import failed.", false, null));
        }
    }

    private Long resolveScopedFileId(Long requestParamFileId, Map<String, Object> body) {
        Object raw = body == null ? null : body.get("fileId");
        if (raw == null || String.valueOf(raw).trim().isBlank()) return requestParamFileId;
        try {
            long bodyId = Long.parseLong(String.valueOf(raw).trim());
            if (requestParamFileId != null && requestParamFileId != bodyId)
                throw new IllegalArgumentException("Conflicting fileId values.");
            return bodyId;
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Invalid fileId. It must be a positive integer.");
        }
    }

    private void checkScope(Long fileId, boolean write) {
        Long userId = authorization.currentUserId();
        var user = userId == null ? null : users.findById(userId).orElse(null);
        String role = user == null || user.getRole() == null ? "" : user.getRole().trim();
        if (user == null || !"ACTIVE".equalsIgnoreCase(user.getStatus())
                || !("SUPER_ADMIN".equalsIgnoreCase(role) || "ADMIN".equalsIgnoreCase(role) || "USER".equalsIgnoreCase(role)))
            throw new AccessDeniedException("Active account required.");
        boolean superAdmin = "SUPER_ADMIN".equalsIgnoreCase(role);
        if (write && !superAdmin && !"ADMIN".equalsIgnoreCase(role)) throw new AccessDeniedException("Administrator required.");
        if (!superAdmin && user.getCompanyId() == null) throw new AccessDeniedException("Company required.");
        if (fileId == null) {
            if (write && !superAdmin) throw new AccessDeniedException("Global settings require super admin.");
            return;
        }
        if (fileId <= 0) throw new IllegalArgumentException("fileId must be positive.");
        var upload = uploads.findById(fileId).orElseThrow(() -> new AccessDeniedException("Dataset unavailable."));
        if (!superAdmin && !Objects.equals(user.getCompanyId(), upload.getCompanyId()))
            throw new AccessDeniedException("Dataset access denied.");
    }

    private Map<String, Object> response(String message, boolean success, Object data) {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("message", message);
        response.put("success", success);
        response.put("data", data);
        return response;
    }
}
