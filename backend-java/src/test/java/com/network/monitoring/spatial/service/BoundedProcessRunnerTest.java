package com.network.monitoring.spatial.service;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BoundedProcessRunnerTest {
    private List<String> command(String mode) {
        String executable = System.getProperty("os.name").toLowerCase().contains("win") ? "java.exe" : "java";
        String java = Path.of(System.getProperty("java.home"), "bin", executable).toString();
        String classpath = System.getProperty("surefire.test.class.path", System.getProperty("java.class.path"));
        return List.of(java, "-cp", classpath, Child.class.getName(), mode);
    }

    @Test void drainsLargeCombinedOutputWithoutDeadlockAndKeepsBoundedTail() throws Exception {
        var result = BoundedProcessRunner.run(command("output"), Path.of("."), 20);
        assertEquals(0, result.exitCode());
        assertTrue(result.output().length() <= 65536);
        assertTrue(result.output().endsWith("END_MARKER"));
    }

    @Test void terminatesAChildThatExceedsTheDeadline() {
        var ex = assertThrows(IOException.class, () -> BoundedProcessRunner.run(command("sleep"), Path.of("."), 1));
        assertTrue(ex.getMessage().contains("timed out"));
    }

    public static class Child {
        public static void main(String[] args) throws Exception {
            if (args[0].equals("sleep")) {
                Thread.sleep(30000);
                return;
            }
            System.out.print("a".repeat(150000));
            System.err.print("b".repeat(150000));
            System.err.print("END_MARKER");
        }
    }
}
