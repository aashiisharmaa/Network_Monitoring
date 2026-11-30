package com.network.monitoring.alarm.ingestion;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.mock.web.MockMultipartFile;

import static org.junit.jupiter.api.Assertions.*;

/** Optional, read-only check using the locally supplied BRD examples; never commits them. */
@EnabledIfEnvironmentVariable(named = "ALARM_BRD_WORKBOOK_DIR", matches = ".+")
class AlarmBrdWorkbookTest {
    @Test void previewsSourceExamplesWithoutClassifyingThem() throws Exception {
        Path dir = Path.of(System.getenv("ALARM_BRD_WORKBOOK_DIR"));
        var parser = new AlarmImportPreviewService();
        check(parser, dir, "Microsoft_Excel_Worksheet.xlsx", "Unique_Alarm", null, "4G");
        check(parser, dir, "Microsoft_Excel_Worksheet1.xlsx", "Alarm Dump", "Nokia", "4G");
        check(parser, dir, "Microsoft_Excel_Worksheet2.xlsx", "Sheet1", "Nokia", "2G");
    }

    private static void check(AlarmImportPreviewService parser, Path dir, String file, String sheet,
                              String oem, String technology) throws Exception {
        byte[] content = Files.readAllBytes(dir.resolve(file));
        var preview = parser.preview(new MockMultipartFile("file", file, "application/octet-stream", content),
                sheet, oem, technology, "Asia/Kolkata");
        System.out.printf("BRD sheet %s: valid=%d rejected=%d%n", sheet, preview.validRows(), preview.rejectedRows());
        if (preview.rejectedRows() > 0) {
            System.out.println("Issue fields in returned sample: " + preview.issues().stream()
                    .collect(java.util.stream.Collectors.groupingBy(issue -> issue.field(), java.util.stream.Collectors.counting())));
        }
        assertTrue(preview.validRows() > 0, "Expected at least one valid example row");
        assertTrue(preview.sample().stream().allMatch(row -> "UNMAPPED".equals(row.customerClassification())));
    }
}
