package com.network.monitoring.spatial.service;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** Drains combined output while a child runs, with a bounded tail and deadline. */
final class BoundedProcessRunner {
    private static final int OUTPUT_LIMIT = 64 * 1024;

    record Result(int exitCode, String output) { }

    static Result run(List<String> args, Path cwd, long timeoutSeconds) throws IOException {
        if (timeoutSeconds <= 0) throw new IllegalArgumentException("Timeout must be positive.");
        Process process = new ProcessBuilder(args).directory(cwd.toFile()).redirectErrorStream(true).start();
        var reader = Executors.newSingleThreadExecutor(task -> {
            Thread thread = new Thread(task, "lb-process-output");
            thread.setDaemon(true);
            return thread;
        });
        try {
            process.getOutputStream().close();
            var output = reader.submit(() -> {
                try (var input = new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8)) {
                    StringBuilder tail = new StringBuilder();
                    char[] buffer = new char[4096];
                    int count;
                    while ((count = input.read(buffer)) != -1) {
                        tail.append(buffer, 0, count);
                        if (tail.length() > OUTPUT_LIMIT) tail.delete(0, tail.length() - OUTPUT_LIMIT);
                    }
                    return tail.toString().trim();
                }
            });
            if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                throw new IOException("Analysis process timed out.");
            }
            return new Result(process.exitValue(), output.get(10, TimeUnit.SECONDS));
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IOException("Analysis process interrupted.", ex);
        } catch (ExecutionException | TimeoutException ex) {
            throw new IOException("Could not collect analysis process output.", ex);
        } finally {
            if (process.isAlive()) process.destroyForcibly();
            reader.shutdownNow();
        }
    }
}
