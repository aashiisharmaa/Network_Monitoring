package com.network.monitoring.spatial.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.network.monitoring.kpi.service.KpiCacheService;
import com.network.monitoring.kpi.service.KpiDynamicDataService;
import com.network.monitoring.kpi.repository.AlarmDataRepository;
import com.network.monitoring.spatial.repository.SiteDataRepository;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.core.task.TaskExecutor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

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
        assertEquals("kpi-only-v3", first.get("calculationVersion"));
        assertTrue(first.get("evidence").toString().contains("indicative screening rule >= 80"));
        assertFalse(((List<?>) first.get("limitations")).isEmpty());
    }

    @Test void absentMetricsAreNotDescribedAsHealthy() {
        var result = service.predictKpiSnapshot(List.of(Map.of("site", "A", "cellName", "A1", "metrics", Map.of())), 10);
        var item = (Map<?, ?>) ((List<?>) result.get("items")).get(0);
        assertTrue(item.get("reasons").toString().contains("not a health assessment"));
    }

    @Test void pagesHaveStableRanksAndDoNotOverlap() {
        var dynamic = mock(KpiDynamicDataService.class);
        var service = new SitePredictionService(dynamic, mock(KpiCacheService.class), mock(SiteDataRepository.class),
                mock(AlarmDataRepository.class), mock(JdbcTemplate.class), mock(TaskExecutor.class));
        var records = IntStream.range(0, 5).mapToObj(i -> Map.<String, Object>of(
                "site", "S", "cellName", "C" + i, "metrics", Map.of("dlprbutilizationrate", 80 + i))).toList();
        when(dynamic.findRecordsByFileId(9L)).thenReturn(records);
        var first = service.recommendations(9L, null, 2, 0);
        var second = service.recommendations(9L, null, 2, 2);
        var last = service.recommendations(9L, null, 2, 4);
        assertEquals(5, first.get("totalCount"));
        assertEquals(true, first.get("truncated"));
        assertEquals(false, last.get("truncated"));
        assertEquals(first.get("revision"), second.get("revision"));
        var firstRows = (List<?>) first.get("data");
        var secondRows = (List<?>) second.get("data");
        assertEquals(1, ((Map<?, ?>) firstRows.get(0)).get("rank"));
        assertEquals(3, ((Map<?, ?>) secondRows.get(0)).get("rank"));
        assertNotEquals(((Map<?, ?>) firstRows.get(0)).get("cellName"), ((Map<?, ?>) secondRows.get(0)).get("cellName"));
    }

    @Test void readinessReportsMissingFieldsWithoutInventingThresholds() {
        var jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForMap(anyString(), eq(9L))).thenReturn(Map.of(
                "rowCount", 10L, "cellCount", 4L, "missingCellRows", 1L, "missingDateRows", 2L));
        when(jdbc.queryForObject(anyString(), eq(Integer.class), eq(9L))).thenReturn(3);
        var service = new SitePredictionService(mock(KpiDynamicDataService.class), mock(KpiCacheService.class),
                mock(SiteDataRepository.class), mock(AlarmDataRepository.class), jdbc, mock(TaskExecutor.class));
        var profile = service.readiness(9L);
        assertEquals(1L, profile.get("missingCellRows"));
        assertEquals(3, profile.get("numericMetricCount"));
        assertTrue(profile.get("limitations").toString().contains("thresholds require review"));
    }

    @Test void outdatedPersistedExplanationsAreRebuiltWithCurrentRules() {
        var jdbc = mock(JdbcTemplate.class);
        var dynamic = mock(KpiDynamicDataService.class);
        when(jdbc.query(anyString(), any(RowMapper.class), eq(9L)))
                .thenReturn(List.of(Map.of("calculationVersion", "kpi-only-v2", "cellName", "old")));
        when(dynamic.findRecordsByFileId(9L)).thenReturn(List.of(
                Map.of("site", "A", "cellName", "A1", "metrics", Map.of("dlprbutilizationrate", 95))));
        var service = new SitePredictionService(dynamic, mock(KpiCacheService.class), mock(SiteDataRepository.class),
                mock(AlarmDataRepository.class), jdbc, mock(TaskExecutor.class));
        var response = service.recommendations(9L, null, 10, 0);
        var item = (Map<?, ?>) ((List<?>) response.get("data")).get(0);
        assertEquals("kpi-only-v3", item.get("calculationVersion"));
        assertEquals("A1", item.get("cellName"));
        assertTrue(item.get("evidence").toString().contains("indicative screening rule >= 80"));
        verify(jdbc, atLeastOnce()).update(contains("DELETE FROM `site_prediction_results`"), eq(9L));
    }

    @Test void calendarValidationRejectsImpossibleOrUnsupportedDates() {
        assertTrue(SitePredictionService.validCalendarDate("2024-02-29"));
        assertTrue(SitePredictionService.validCalendarDate("2024-02-29 12:30:00"));
        assertTrue(SitePredictionService.validCalendarDate("2024-02-29T12:30:00+0530"));
        assertFalse(SitePredictionService.validCalendarDate("2024-02-30"));
        assertFalse(SitePredictionService.validCalendarDate("2024-02-29T25:00:00"));
        assertFalse(SitePredictionService.validCalendarDate("17/01/2024"));
    }
}
