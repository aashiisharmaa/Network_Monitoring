package com.network.monitoring.alarm.ingestion;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.network.monitoring.alarm.dto.AlarmConfiguration.Feed;
import com.network.monitoring.alarm.dto.AlarmImport.AlarmRow;
import com.network.monitoring.alarm.dto.AlarmModels.Frozen;
import com.network.monitoring.alarm.dto.AlarmModels.Scope;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import java.nio.file.Files;
import java.nio.file.Path;
import org.springframework.mock.web.MockMultipartFile;
import static org.junit.jupiter.api.Assertions.*;

class AlarmSourceRowsTest {
    @Test void preservesConflictingSourceRowsWithoutChangingLegacyIdentityPolicy() {
        var feed = new Feed(3, 2, "EXAMPLE", "Example", "NOKIA", "4G", "XLSX", "Alarm Dump", "Asia/Kolkata", "SNAPSHOT", 2L, true, 1);
        var scope = Map.of("MUM", new Scope(2, "Mumbai", "Example"));
        var time = Instant.parse("2024-10-08T12:30:00Z");
        var a = new AlarmRow(52, "NOKIA", "4G", "MUM", "object", "site", "7652", "Notification", "Minor", "UNMAPPED", time.minusSeconds(60), "server A");
        var b = new AlarmRow(53, "NOKIA", "4G", "MUM", "object", "site", "7652", "Notification", "Minor", "UNMAPPED", time.minusSeconds(60), "server B");
        var normalizer = new AlarmObservationNormalizer(new ObjectMapper());
        var v2 = new Frozen(feed, scope, List.of(), List.of(), "", "oss-snapshot-v2");
        assertThrows(RuntimeException.class, () -> normalizer.normalize(v2, time, List.of(a, b)));
        var rows = new Frozen(feed, scope, List.of(), List.of(), "", "oss-source-rows-v1");
        var observations = normalizer.normalize(rows, time, List.of(a, b));
        assertEquals(2, observations.size());
        assertNotEquals(observations.keySet(), normalizer.normalize(rows, time.plusSeconds(1), List.of(a, b)).keySet());
    }

    @Test @EnabledIfEnvironmentVariable(named="ALARM_OPEN_WORKBOOK", matches=".+")
    void preservesEveryHistoricalWorkbookRow() throws Exception {
        byte[] bytes = Files.readAllBytes(Path.of(System.getenv("ALARM_OPEN_WORKBOOK")));
        var parsed = new AlarmImportPreviewService().parse(new MockMultipartFile("file", "historical.xlsx", "application/octet-stream", bytes), "Alarm Dump", "Nokia", "4G", "Asia/Kolkata", true);
        assertEquals(0, parsed.validation().rejectedRows());
        var feed = new Feed(3, 2, "EXAMPLE", "Example", "NOKIA", "4G", "XLSX", "Alarm Dump", "Asia/Kolkata", "SNAPSHOT", 2L, true, 1);
        var config = new Frozen(feed, Map.of("MUM", new Scope(2, "Mumbai", "Example")), List.of(), List.of(), "", "oss-source-rows-v1");
        assertEquals(109, new AlarmObservationNormalizer(new ObjectMapper()).normalize(config, Instant.parse("2024-10-08T12:30:00Z"), parsed.rows()).size());
    }
}
