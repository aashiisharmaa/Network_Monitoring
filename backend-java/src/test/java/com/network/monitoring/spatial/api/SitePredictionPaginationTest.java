package com.network.monitoring.spatial.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;
import com.network.monitoring.spatial.service.LbPredictionService;
import com.network.monitoring.spatial.service.SitePredictionService;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SitePredictionPaginationTest {
    @Test void rejectsPagesFromChangedResultSet() {
        var service = mock(SitePredictionService.class);
        when(service.recommendations(1L, null, 2, 2)).thenReturn(Map.of("revision", "new"));
        var controller = new SitePredictionController(service, mock(LbPredictionService.class));
        assertEquals(409, controller.recommendations(1L, null, 2, 2, "old").getStatusCode().value());
        assertEquals(200, controller.recommendations(1L, null, 2, 2, "new").getStatusCode().value());
    }

    @Test void unexpectedAnalysisErrorsDoNotExposeInternalPaths() throws Exception {
        var lb = mock(LbPredictionService.class);
        when(lb.runWcf(eq(1L), isNull(), anyMap())).thenThrow(new java.io.IOException("private/path/details"));
        var controller = new SitePredictionController(mock(SitePredictionService.class), lb);
        var result = controller.lbWcfPrediction(1L, null, null, null, null);
        assertEquals(500, result.getStatusCode().value());
        assertEquals("LB analysis failed. Check the server logs.", result.getBody().get("message"));
    }
}
