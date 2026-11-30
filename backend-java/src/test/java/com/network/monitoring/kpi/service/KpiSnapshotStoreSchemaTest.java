package com.network.monitoring.kpi.service;

import java.sql.SQLException;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class KpiSnapshotStoreSchemaTest {
    @Test void missingTableExplainsWhichMigrationToApply() {
        var jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForList(anyString())).thenThrow(new BadSqlGrammarException("check", "SELECT", new SQLException("missing", "42S02", 1146)));
        var store = new KpiSnapshotStore(jdbc, mock(PlatformTransactionManager.class));
        assertTrue(assertThrows(IllegalStateException.class, store::verifySchema).getMessage().contains("002_kpi_ingestion_ledger.sql"));
    }

    @Test void permissionFailureIsNotMisreportedAsMissingTable() {
        var jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForList(anyString())).thenThrow(new BadSqlGrammarException("check", "SELECT", new SQLException("denied", "42000", 1142)));
        var store = new KpiSnapshotStore(jdbc, mock(PlatformTransactionManager.class));
        String message = assertThrows(IllegalStateException.class, store::verifySchema).getMessage();
        assertTrue(message.contains("permissions"));
        assertFalse(message.contains("002_kpi_ingestion_ledger.sql"));
    }
}
