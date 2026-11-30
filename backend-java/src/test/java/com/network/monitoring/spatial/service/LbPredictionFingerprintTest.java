package com.network.monitoring.spatial.service;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class LbPredictionFingerprintTest {
    @TempDir Path directory;

    @Test void fingerprintsExactInputBytes() throws Exception {
        Path file = directory.resolve("input");
        Files.writeString(file, "abc");
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", LbPredictionService.sha256(file));
        Files.writeString(file, "abd");
        assertNotEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", LbPredictionService.sha256(file));
    }

    @Test void aProvidedButRejectedTaFileIsNotReportedAsUsed() {
        var result = new LinkedHashMap<String, Object>();
        result.put("summary", Map.of("ta_input_used", false));
        LbPredictionService.putTaUsage(result, true);
        assertEquals(true, result.get("taInputProvided"));
        assertEquals(false, result.get("taInputUsed"));
        result.put("summary", Map.of("ta_input_used", true));
        LbPredictionService.putTaUsage(result, true);
        assertEquals(true, result.get("taInputUsed"));
        LbPredictionService.putTaUsage(result, false);
        assertEquals(false, result.get("taInputUsed"));
    }

    @Test void engineFingerprintsChangeWhenSourceChanges() throws Exception {
        Path main = directory.resolve("main.py");
        Path engine = directory.resolve("lb_service.py");
        Files.writeString(main, "main");
        Files.writeString(engine, "engine v1");
        var before = LbPredictionService.engineSourceHashes(main);
        Files.writeString(engine, "engine v2");
        var after = LbPredictionService.engineSourceHashes(main);
        assertEquals(before.get("main.py"), after.get("main.py"));
        assertNotEquals(before.get("lb_service.py"), after.get("lb_service.py"));
    }
}
