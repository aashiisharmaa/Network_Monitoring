package com.network.monitoring.kpi.service;

import com.network.monitoring.ingestion.repository.UploadHistoryRepository;
import com.network.monitoring.kpi.repository.ThresholdRepository;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class SettingServiceReadTest {
    @Test void readingMissingGlobalDefaultsDoesNotWrite() {
        var thresholds = mock(ThresholdRepository.class);
        when(thresholds.findFirstByFileIdIsNullOrderByIdAsc()).thenReturn(Optional.empty());
        var service = new SettingService(thresholds, mock(UploadHistoryRepository.class));
        var result = service.getSettings(null);
        assertNull(result.get("id"));
        assertEquals(Map.of(), result.get("thresholdOperators"));
        verify(thresholds, never()).save(any());
    }

    @Test void explicitGlobalUpdateCreatesTheRowOnce() {
        var thresholds = mock(ThresholdRepository.class);
        when(thresholds.findFirstByFileIdIsNullOrderByIdAsc()).thenReturn(Optional.empty());
        when(thresholds.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        var service = new SettingService(thresholds, mock(UploadHistoryRepository.class));
        var result = service.updateSettings(null, Map.of("DL_PRB_Utilization_Rate", 80));
        assertEquals(80.0, result.get("DL_PRB_Utilization_Rate"));
        verify(thresholds, times(1)).save(any());
    }
}
