package com.network.monitoring.spatial.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.network.monitoring.kpi.service.KpiCacheService;
import com.network.monitoring.kpi.service.KpiDynamicDataService;
import com.network.monitoring.kpi.repository.AlarmDataRepository;
import com.network.monitoring.spatial.repository.SiteDataRepository;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.core.task.TaskExecutor;
import org.springframework.jdbc.core.JdbcTemplate;

class SitePredictionScreeningTest {
    private final SitePredictionService service = new SitePredictionService(
            mock(KpiDynamicDataService.class), mock(KpiCacheService.class), mock(SiteDataRepository.class),
            mock(AlarmDataRepository.class), mock(JdbcTemplate.class), mock(TaskExecutor.class));

    @Test void ranksTriggeredRulesBeforeObserveAndDisclosesLimitations() {
        var records = List.<Map<String, Object>>of(
                Map.of("site", "A", "cellName", "A1", "metrics", Map.of("dlprbutilizationrate", 20)),
                Map.of("site", "B", "cellName", "B1", "metrics", Map.of("dlprbutilizationrate", 95)));
        var result = service.predictKpiSnapshot(records, 10);
        var items = (List<?>) result.get("items");
        var first = (Map<?, ?>) items.get(0);
        assertEquals("B1", first.get("cellName"));
        assertEquals("kpi-only-v2", first.get("calculationVersion"));
        assertFalse(((List<?>) first.get("limitations")).isEmpty());
    }

    @Test void absentMetricsAreNotDescribedAsHealthy() {
        var result = service.predictKpiSnapshot(List.of(Map.of("site", "A", "cellName", "A1", "metrics", Map.of())), 10);
        var item = (Map<?, ?>) ((List<?>) result.get("items")).get(0);
        assertTrue(item.get("reasons").toString().contains("not a health assessment"));
    }
}
