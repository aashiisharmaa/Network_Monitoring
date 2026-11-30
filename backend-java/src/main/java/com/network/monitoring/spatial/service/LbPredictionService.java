package com.network.monitoring.spatial.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.network.monitoring.kpi.service.KpiCacheService;
import com.network.monitoring.kpi.service.KpiDynamicDataService;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Semaphore;
import java.util.zip.ZipFile;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.jdbc.core.JdbcTemplate;

@Service
public class LbPredictionService {

    private final KpiDynamicDataService kpiDynamicDataService;
    private final KpiCacheService kpiCacheService;
    private final JdbcTemplate jdbc;
    private final Semaphore taPreviewSlot = new Semaphore(1);
    private final ObjectMapper mapper = new ObjectMapper();

    @Value("${app.python-service-path}")
    private String pythonServicePath;

    @Value("${app.python-venv-path:}")
    private String pythonVenvPath;

    @Value("${app.python-bin:}")
    private String pythonBin;

    @Value("${app.lb-process-timeout-seconds:600}")
    private long processTimeoutSeconds = 600;

    public LbPredictionService(KpiDynamicDataService kpiDynamicDataService,
                               KpiCacheService kpiCacheService, JdbcTemplate jdbc) {
        this.kpiDynamicDataService = kpiDynamicDataService;
        this.kpiCacheService = kpiCacheService;
        this.jdbc = jdbc;
    }

    public static class PreviewBusyException extends RuntimeException {
        public PreviewBusyException() { super("TA preview is busy. Try again shortly."); }
    }

    public Map<String, Object> previewTa(Long fileId, MultipartFile taFile) throws IOException {
        if (fileId == null || fileId <= 0) throw new IllegalArgumentException("A KPI file is required.");
        if (taFile == null || taFile.isEmpty() || taFile.getSize() > 10 * 1024 * 1024)
            throw new IllegalArgumentException("TA preview requires a non-empty file of at most 10 MiB.");
        String name = taFile.getOriginalFilename() == null ? "" : taFile.getOriginalFilename().toLowerCase(Locale.ROOT);
        String extension = name.endsWith(".csv") ? ".csv" : name.endsWith(".xlsx") ? ".xlsx" : "";
        if (extension.isEmpty()) throw new IllegalArgumentException("TA preview supports CSV and XLSX files.");
        if (!taPreviewSlot.tryAcquire()) throw new PreviewBusyException();
        Path workDir = null;
        try {
            Long rowCount = jdbc.queryForObject("SELECT COUNT(*) FROM kpidynamicdata WHERE fileId=?", Long.class, fileId);
            if (rowCount == null || rowCount == 0) throw new IllegalArgumentException("No database-backed KPI rows are available for TA preview.");
            if (rowCount > 100000) throw new IllegalArgumentException("TA preview supports at most 100,000 KPI rows.");
            var records = kpiDynamicDataService.findRecordsByFileId(fileId);
            if (records.isEmpty() || records.size() > 100000 || records.size() != rowCount.longValue())
                throw new IllegalArgumentException("KPI rows changed or exceed the TA preview limit; refresh and retry.");
            workDir = Files.createTempDirectory("lb-ta-preview-");
            Path kpi = workDir.resolve("kpi.xlsx");
            Path ta = workDir.resolve("ta" + extension);
            Path output = workDir.resolve("preview.json");
            taFile.transferTo(ta.toFile());
            if (extension.equals(".xlsx")) validatePreviewArchive(ta);
            writeWorkbook(flattenRecords(records), kpi);
            var args = new ArrayList<>(resolvePythonCommand());
            args.addAll(List.of(getPythonMainPath().toString(), "preview-lb-ta", "--kpi-input", kpi.toString(),
                    "--ta-input", ta.toString(), "--json-out", output.toString()));
            var result = BoundedProcessRunner.run(args, getWorkspaceRoot(), 120);
            if (result.exitCode() != 0 || !Files.isRegularFile(output))
                throw new IllegalArgumentException("TA preview could not parse the file. Check its format and values.");
            Map<String, Object> payload = mapper.readValue(Files.readString(output, StandardCharsets.UTF_8), new TypeReference<>() {});
            payload.put("taInputSha256", sha256(ta));
            return payload;
        } finally {
            cleanup(workDir);
            taPreviewSlot.release();
        }
    }

    private void validatePreviewArchive(Path path) throws IOException {
        try (var zip = new ZipFile(path.toFile())) {
            var entries = zip.entries();
            long total = 0;
            int count = 0;
            while (entries.hasMoreElements()) {
                var entry = entries.nextElement();
                if (++count > 1000 || entry.getSize() < 0 || entry.getSize() > 64L * 1024 * 1024)
                    throw new IllegalArgumentException("TA workbook exceeds preview archive limits.");
                total += entry.getSize();
                if (total > 64L * 1024 * 1024) throw new IllegalArgumentException("TA workbook exceeds preview archive limits.");
            }
        } catch (java.util.zip.ZipException ex) {
            throw new IllegalArgumentException("TA workbook is not a valid XLSX file.");
        }
    }

    public Map<String, Object> runWcf(Long fileId, MultipartFile taFile, Map<String, Object> request) throws IOException {
        if (fileId == null || fileId <= 0) {
            throw new IllegalArgumentException("fileId is required.");
        }
        List<Map<String, Object>> records = kpiDynamicDataService.findRecordsByFileId(fileId);
        String inputSource = "database";
        if (records.isEmpty()) {
            inputSource = "cache";
            records = kpiDynamicDataService.getRecordsFromCachePayload(kpiCacheService.readKpiCache(fileId));
        }
        if (records.isEmpty()) {
            throw new IllegalArgumentException("No KPI records found for fileId " + fileId + ".");
        }

        Path workDir = Files.createTempDirectory("lb-wcf-");
        Path kpiInput = workDir.resolve("kpi_input.xlsx");
        Path configPath = workDir.resolve("config.json");
        Path resultPath = workDir.resolve("result.json");
        Path outputPath = workDir.resolve("lb_wcf_output.xlsx");
        Path taInput = null;

        try {
            writeWorkbook(flattenRecords(records), kpiInput);
            Map<String, Object> config = buildConfig(request);
            Files.writeString(configPath, mapper.writerWithDefaultPrettyPrinter().writeValueAsString(config), StandardCharsets.UTF_8);

            if (taFile != null && !taFile.isEmpty()) {
                String name = taFile.getOriginalFilename() == null ? "ta_input.xlsx" : taFile.getOriginalFilename();
                String cleaned = safeFilename(name);
                if (cleaned.equals(".") || cleaned.equals("..")) throw new IllegalArgumentException("Invalid TA filename.");
                Path taDirectory = Files.createDirectory(workDir.resolve("ta"));
                taInput = taDirectory.resolve(cleaned);
                taFile.transferTo(taInput.toFile());
            }
            String analysisInputHash = sha256(kpiInput);
            String taInputHash = taInput == null ? null : sha256(taInput);
            Path pythonMain = getPythonMainPath();
            Map<String, String> engineHashesBefore = engineSourceHashes(pythonMain);

            List<String> args = new ArrayList<>(resolvePythonCommand());
            args.add(pythonMain.toString());
            args.add("run-lb-wcf");
            args.add("--kpi-input");
            args.add(kpiInput.toString());
            if (taInput != null) {
                args.add("--ta-input");
                args.add(taInput.toString());
            }
            args.add("--config");
            args.add(configPath.toString());
            args.add("--json-out");
            args.add(resultPath.toString());
            args.add("--output");
            args.add(outputPath.toString());

            var result = BoundedProcessRunner.run(args, getWorkspaceRoot(), processTimeoutSeconds > 0 ? processTimeoutSeconds : 600);
            if (result.exitCode() != 0) {
                throw new IllegalArgumentException(cleanPythonError(result.output()));
            }
            if (!Files.exists(resultPath)) {
                throw new IllegalStateException("Python LB prediction did not produce JSON output.");
            }

            Map<String, Object> payload = mapper.readValue(Files.readString(resultPath, StandardCharsets.UTF_8), new TypeReference<>() {});
            Map<String, String> engineHashesAfter;
            try {
                engineHashesAfter = engineSourceHashes(pythonMain);
            } catch (IOException ex) {
                engineHashesAfter = Map.of();
            }
            payload.put("fileId", fileId);
            putTaUsage(payload, taInput != null);
            Map<String, Object> provenance = new LinkedHashMap<>();
            provenance.put("completedAtUtc", Instant.now().toString());
            provenance.put("inputSource", inputSource);
            provenance.put("inputRows", records.size());
            provenance.put("fileId", fileId);
            provenance.put("analysisInputSha256", analysisInputHash);
            provenance.put("taInputSha256", taInputHash);
            provenance.put("resultJsonSha256", sha256(resultPath));
            provenance.put("engineSourcesBeforeSha256", engineHashesBefore);
            provenance.put("engineSourcesAfterSha256", engineHashesAfter);
            provenance.put("engineSourcesChangedDuringRun", !engineHashesBefore.equals(engineHashesAfter));
            provenance.put("settings", config);
            provenance.put("limitations", "Source hashes are observations before and after execution, not proof of loaded code. Dependencies, source data and results are not retained or pinned; this manifest alone cannot reproduce a run.");
            payload.put("inputProvenance", provenance);
            return payload;
        } finally {
            cleanup(workDir);
        }
    }

    static String sha256(Path path) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (var input = Files.newInputStream(path)) {
                byte[] buffer = new byte[8192];
                int count;
                while ((count = input.read(buffer)) != -1) digest.update(buffer, 0, count);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }

    static Map<String, String> engineSourceHashes(Path main) throws IOException {
        Map<String, String> hashes = new LinkedHashMap<>();
        hashes.put("main.py", sha256(main));
        hashes.put("lb_service.py", sha256(main.resolveSibling("lb_service.py")));
        return hashes;
    }

    static void putTaUsage(Map<String, Object> payload, boolean provided) {
        Object summary = payload.get("summary");
        Object used = summary instanceof Map<?, ?> map ? map.get("ta_input_used") : null;
        payload.put("taInputProvided", provided);
        payload.put("taInputUsed", provided && Boolean.TRUE.equals(used));
    }

    private Map<String, Object> buildConfig(Map<String, Object> request) {
        Map<String, Object> config = new LinkedHashMap<>();
        String method = stringValue(request == null ? null : request.get("method"));
        config.put("method", method.isBlank() ? "both" : method);
        config.put("quantile", numberOrDefault(request == null ? null : request.get("quantile"), 0.10));
        config.put("ml_mode", (int) numberOrDefault(request == null ? null : request.get("mlMode"), 3));
        return config;
    }

    private List<Map<String, Object>> flattenRecords(List<Map<String, Object>> records) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Map<String, Object> record : records) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("Date", record.get("date"));
            row.put("Cell", firstNonBlank(record.get("cellName"), dimension(record, "cell", "cellname", "shortname", "short_name")));
            row.put("Site", firstNonBlank(record.get("site"), dimension(record, "site", "siteid", "site_id")));
            row.put("Band", firstNonBlank(record.get("band"), dimension(record, "band", "layer", "carrier")));
            row.put("Sector", firstNonBlank(record.get("sectorid"), record.get("sectorname"), dimension(record, "sector", "sectorid", "sector_id")));
            row.put("Groups", firstNonBlank(record.get("groups"), dimension(record, "groups", "group", "cluster")));

            objectMap(record.get("dimensions")).forEach(row::put);
            Map<String, Object> metrics = objectMap(record.get("metrics"));
            metrics.forEach(row::put);
            addAlias(row, metrics, "DL_throughput", "dlthroughput", "userdl", "thpdl", "throughputuedl", "dluserthroughput");
            addAlias(row, metrics, "PRB DL Utilization %", "dlprb", "prbdl", "dlresourceblock", "dlutilization", "dlutilisation");
            addAlias(row, metrics, "Total Traffic(MB)", "trafficmb", "datavolumemb", "traffic");
            addAlias(row, metrics, "Total Traffic(GB)", "trafficgb", "datavolumegb");
            addAlias(row, metrics, "Avg_number_of_RRC_users", "meanrrc", "avgconnecteduser", "connecteduser");
            addAlias(row, metrics, "Inter_freq_HOSR%", "interfreqhosr", "interfrequencyhosr");
            addAlias(row, metrics, "RRC_SR%", "rrcsuccess", "rrcsr", "rrcsetup");
            rows.add(row);
        }
        return rows;
    }

    private void addAlias(Map<String, Object> row, Map<String, Object> metrics, String alias, String... tokens) {
        if (row.get(alias) != null) {
            return;
        }
        for (Map.Entry<String, Object> entry : metrics.entrySet()) {
            String key = normalize(entry.getKey());
            for (String token : tokens) {
                if (key.contains(normalize(token))) {
                    row.put(alias, entry.getValue());
                    return;
                }
            }
        }
    }

    private void writeWorkbook(List<Map<String, Object>> rows, Path outputPath) throws IOException {
        try (SXSSFWorkbook workbook = new SXSSFWorkbook(200)) {
            workbook.setCompressTempFiles(true);
            Sheet sheet = workbook.createSheet("Input");
            LinkedHashSet<String> headers = new LinkedHashSet<>();
            for (Map<String, Object> row : rows) {
                headers.addAll(row.keySet());
            }
            Row headerRow = sheet.createRow(0);
            int col = 0;
            for (String header : headers) {
                headerRow.createCell(col++).setCellValue(header);
            }
            int rowIndex = 1;
            for (Map<String, Object> item : rows) {
                Row excelRow = sheet.createRow(rowIndex++);
                col = 0;
                for (String header : headers) {
                    Cell cell = excelRow.createCell(col++);
                    Object value = item.get(header);
                    if (value instanceof Number number) {
                        cell.setCellValue(number.doubleValue());
                    } else if (value instanceof Boolean bool) {
                        cell.setCellValue(bool);
                    } else if (value != null) {
                        cell.setCellValue(String.valueOf(value));
                    }
                }
            }
            try (var stream = Files.newOutputStream(outputPath)) {
                workbook.write(stream);
            } finally {
                workbook.dispose();
            }
        }
    }

    private List<String> resolvePythonCommand() {
        String envBin = pythonBin == null ? "" : pythonBin.trim();
        if (!envBin.isEmpty() && canExecutePythonCommand(envBin)) return List.of(envBin);
        String venvPython = pythonVenvPath == null ? "" : pythonVenvPath.trim();
        if (!venvPython.isEmpty() && canExecutePythonCommand(venvPython)) return List.of(venvPython);
        Path defaultVenvPython = getWorkspaceRoot().resolve("python service").resolve(".venv").resolve("Scripts").resolve("python.exe");
        if (Files.exists(defaultVenvPython) && canExecutePythonCommand(defaultVenvPython.toString())) return List.of(defaultVenvPython.toString());
        if (canExecutePythonCommand("py", "-3")) return List.of("py", "-3");
        if (canExecutePythonCommand("python3")) return List.of("python3");
        if (canExecutePythonCommand("python")) return List.of("python");
        throw new IllegalStateException("Python runtime could not be resolved. Set PYTHON_BIN or PROJECT_VENV_PYTHON.");
    }

    private boolean canExecutePythonCommand(String... commandAndArgs) {
        try {
            String[] probe = Arrays.copyOf(commandAndArgs, commandAndArgs.length + 1);
            probe[probe.length - 1] = "--version";
            return BoundedProcessRunner.run(Arrays.asList(probe), getWorkspaceRoot(), 5).exitCode() == 0;
        } catch (Exception ignored) {
            return false;
        }
    }

    private Path getPythonServiceDir() {
        Path configured = Paths.get(pythonServicePath == null || pythonServicePath.isBlank() ? "python service" : pythonServicePath.trim());
        return configured.isAbsolute() ? configured.toAbsolutePath().normalize() : getWorkspaceRoot().resolve(configured).toAbsolutePath().normalize();
    }

    private Path getPythonMainPath() {
        return getPythonServiceDir().resolve("main.py");
    }

    private Path getWorkspaceRoot() {
        Path cwd = Paths.get(System.getProperty("user.dir")).toAbsolutePath().normalize();
        String name = cwd.getFileName() == null ? "" : cwd.getFileName().toString().toLowerCase(Locale.ROOT);
        if ("backend-java".equals(name) || "backend".equals(name)) {
            Path parent = cwd.getParent();
            if (parent != null) return parent;
        }
        return cwd;
    }

    private void cleanup(Path directory) {
        if (directory == null || !Files.exists(directory)) return;
        try (var paths = Files.walk(directory)) {
            paths.sorted((a, b) -> b.compareTo(a)).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                }
            });
        } catch (IOException ignored) {
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> objectMap(Object value) {
        if (!(value instanceof Map<?, ?> map)) return Map.of();
        Map<String, Object> result = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            if (entry.getKey() != null) result.put(String.valueOf(entry.getKey()), entry.getValue());
        }
        return result;
    }

    private Object dimension(Map<String, Object> record, String... keys) {
        Map<String, Object> dimensions = objectMap(record.get("dimensions"));
        for (String key : keys) {
            Object value = dimensions.get(key);
            if (value != null && !String.valueOf(value).isBlank()) return value;
        }
        return null;
    }

    private Object firstNonBlank(Object... values) {
        for (Object value : values) {
            if (value != null && !String.valueOf(value).isBlank()) return value;
        }
        return null;
    }

    private String stringValue(Object value) {
        return value == null ? "" : String.valueOf(value).trim();
    }

    private double numberOrDefault(Object value, double fallback) {
        if (value instanceof Number number) return number.doubleValue();
        try {
            return value == null ? fallback : Double.parseDouble(String.valueOf(value));
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private String normalize(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    private String safeFilename(String value) {
        String cleaned = String.valueOf(value == null ? "input.xlsx" : value).replaceAll("[\\\\/:*?\"<>|]", "_");
        return cleaned.isBlank() ? "input.xlsx" : cleaned;
    }

    private String cleanPythonError(String value) {
        String message = stringValue(value);
        if (message.isBlank()) {
            return "LB/WCF prediction failed.";
        }
        String[] lines = message.split("\\R");
        for (int i = lines.length - 1; i >= 0; i--) {
            String line = lines[i].trim();
            int valueErrorIndex = line.indexOf("ValueError:");
            if (valueErrorIndex >= 0) {
                return line.substring(valueErrorIndex + "ValueError:".length()).trim();
            }
            if (!line.isBlank() && !line.startsWith("File ") && !line.startsWith("Traceback")) {
                return line;
            }
        }
        return message;
    }

}
