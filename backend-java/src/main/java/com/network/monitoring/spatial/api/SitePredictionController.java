package com.network.monitoring.spatial.api;

import com.network.monitoring.spatial.service.LbPredictionService;
import com.network.monitoring.spatial.service.SitePredictionService;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@RestController
@RequestMapping({"/site-prediction", "/api/v1/site-prediction"})
public class SitePredictionController {
    private static final Logger log = LoggerFactory.getLogger(SitePredictionController.class);

    private final SitePredictionService sitePredictionService;
    private final LbPredictionService lbPredictionService;

    public SitePredictionController(SitePredictionService sitePredictionService,
                                    LbPredictionService lbPredictionService) {
        this.sitePredictionService = sitePredictionService;
        this.lbPredictionService = lbPredictionService;
    }

    @GetMapping("/recommendations")
    public ResponseEntity<Map<String, Object>> recommendations(
            @RequestParam("fileId") Long fileId,
            @RequestParam(value = "site", required = false) String site,
            @RequestParam(value = "limit", required = false) Integer limit,
            @RequestParam(value = "offset", required = false) Integer offset,
            @RequestParam(value = "revision", required = false) String revision) {
        Map<String, Object> result = sitePredictionService.recommendations(fileId, site, limit, offset);
        if (revision != null && !revision.equals(result.get("revision"))) {
            return ResponseEntity.status(409).body(errorResponse("Recommendations changed. Refresh the analysis before loading more results."));
        }
        return ResponseEntity.ok(response(
                "Site prediction recommendations retrieved successfully.",
                result
        ));
    }

    @GetMapping("/summary")
    public ResponseEntity<Map<String, Object>> summary(@RequestParam("fileId") Long fileId) {
        return ResponseEntity.ok(response(
                "Site prediction summary retrieved successfully.",
                sitePredictionService.summary(fileId)
        ));
    }

    @GetMapping("/readiness")
    public ResponseEntity<Map<String, Object>> readiness(@RequestParam("fileId") Long fileId) {
        return ResponseEntity.ok(response("Prediction input profile retrieved.", sitePredictionService.readiness(fileId)));
    }

    @PostMapping("/lb-wcf")
    public ResponseEntity<Map<String, Object>> lbWcfPrediction(
            @RequestParam("fileId") Long fileId,
            @RequestParam(value = "taFile", required = false) MultipartFile taFile,
            @RequestParam(value = "method", required = false) String method,
            @RequestParam(value = "quantile", required = false) Double quantile,
            @RequestParam(value = "mlMode", required = false) Integer mlMode) {
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("method", method);
            body.put("quantile", quantile);
            body.put("mlMode", mlMode);
            return ResponseEntity.ok(response(
                    "LB worst-cell prediction completed successfully.",
                    lbPredictionService.runWcf(fileId, taFile, body)
            ));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(errorResponse(ex.getMessage()));
        } catch (Exception ex) {
            log.error("LB analysis failed for file {}", fileId, ex);
            return ResponseEntity.status(500).body(errorResponse("LB analysis failed. Check the server logs."));
        }
    }

    @PostMapping("/ta-preview")
    public ResponseEntity<Map<String, Object>> previewTa(@RequestParam("fileId") Long fileId,
                                                          @RequestParam("taFile") MultipartFile taFile) {
        try {
            return ResponseEntity.ok(response("TA preview completed.", lbPredictionService.previewTa(fileId, taFile)));
        } catch (LbPredictionService.PreviewBusyException ex) {
            return ResponseEntity.status(503).header("Retry-After", "10").body(errorResponse(ex.getMessage()));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(errorResponse(ex.getMessage()));
        } catch (Exception ex) {
            log.error("TA preview failed for file {}", fileId, ex);
            return ResponseEntity.status(500).body(errorResponse("TA preview failed. Check the server logs."));
        }
    }

    private Map<String, Object> response(String message, Object data) {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("success", true);
        response.put("message", message);
        response.put("data", data);
        return response;
    }

    private Map<String, Object> errorResponse(String message) {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("success", false);
        response.put("message", message == null || message.isBlank() ? "Unexpected error" : message);
        return response;
    }

}
