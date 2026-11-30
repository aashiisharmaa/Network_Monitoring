package com.network.monitoring.spatial.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import com.network.monitoring.kpi.repository.AlarmDataRepository;
import com.network.monitoring.kpi.service.KpiCacheService;
import com.network.monitoring.kpi.service.KpiDynamicDataService;
import com.network.monitoring.spatial.repository.SiteDataRepository;
import java.sql.DriverManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.core.task.TaskExecutor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

class PredictionReadinessMysqlTest {
    @Test @EnabledIfEnvironmentVariable(named = "KPI_TEST_DB_URL", matches = ".+")
    void detectsTimestampPrecisionLossAndToleratesMalformedDimensions() throws Exception {
        String url = System.getenv("KPI_TEST_DB_URL");
        assertTrue(url.startsWith("jdbc:mysql://127.0.0.1:13316/kpi_project_test?"), "Only the disposable project fixture is allowed");
        try (var connection = DriverManager.getConnection(url, System.getenv("KPI_TEST_DB_USER"), System.getenv("KPI_TEST_DB_PASSWORD"))) {
            var jdbc = new JdbcTemplate(new SingleConnectionDataSource(connection, true));
            jdbc.execute("CREATE TEMPORARY TABLE kpidynamicdata (fileId BIGINT, cellName VARCHAR(100), dateValue VARCHAR(64), dimensionsJson LONGTEXT)");
            jdbc.execute("CREATE TEMPORARY TABLE kpi_metric_values (fileId BIGINT, metricKey VARCHAR(100), metricValue DOUBLE)");
            jdbc.update("INSERT INTO kpidynamicdata VALUES (?,?,?,?)", 9L, "CELL1", "2024-01-17", "{\"date\":\"2024-01-17 12:00:00\"}");
            jdbc.update("INSERT INTO kpidynamicdata VALUES (?,?,?,?)", 9L, "CELL2", "2024-01-17T12:00", "{\"date\":\"2024-01-17 12:00:00\"}");
            jdbc.update("INSERT INTO kpidynamicdata VALUES (?,?,?,?)", 9L, "CELL3", "2024-01-17", "invalid-json");
            jdbc.update("INSERT INTO kpidynamicdata VALUES (?,?,?,?)", 9L, "CELL4", "17/01/2024", "{}");
            jdbc.update("INSERT INTO kpidynamicdata VALUES (?,?,?,?)", 9L, "CELL5", "", "{}");
            jdbc.update("INSERT INTO kpidynamicdata VALUES (?,?,?,?)", 9L, "CELL6", "2024-01-17T12:00:00Z", "{}");
            jdbc.update("INSERT INTO kpidynamicdata VALUES (?,?,?,?)", 9L, "CELL7", "2024-02-30", "{}");
            jdbc.update("INSERT INTO kpidynamicdata VALUES (?,?,?,?)", 9L, "CELL8", "2024-02-29T25:00:00", "{}");
            var service = new SitePredictionService(mock(KpiDynamicDataService.class), mock(KpiCacheService.class),
                    mock(SiteDataRepository.class), mock(AlarmDataRepository.class), jdbc, mock(TaskExecutor.class));
            var profile = service.readiness(9L);
            assertEquals(8L, ((Number) profile.get("rowCount")).longValue());
            assertEquals(1L, ((Number) profile.get("timePrecisionMismatchRows")).longValue());
            assertEquals(3L, ((Number) profile.get("dateOnlyRows")).longValue());
            assertEquals(3L, ((Number) profile.get("timestampFormatRows")).longValue());
            assertEquals(1L, ((Number) profile.get("otherDateFormatRows")).longValue());
            assertEquals(1L, ((Number) profile.get("missingDateRows")).longValue());
            assertEquals(6, ((Number) profile.get("dateValuesChecked")).intValue());
            assertEquals(3L, ((Number) profile.get("invalidDateValues")).longValue());
            assertEquals(false, profile.get("dateValidationSampled"));
        }
    }
}
