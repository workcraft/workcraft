package org.workcraft.tasks;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

class ExternalProcessTaskTests {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    private static final class CancellableMonitor extends BasicProgressMonitor<ExternalProcessOutput> {
        private volatile boolean cancelRequested = false;
        // Written by the process reader thread
        private final ByteArrayOutputStream output = new ByteArrayOutputStream();

        @Override
        public boolean isCancelRequested() {
            return cancelRequested;
        }

        @Override
        public void stdout(byte[] data) {
            output.writeBytes(data);
        }

        void cancel() {
            cancelRequested = true;
        }

        // Processes of the tool stubs that printed their id
        List<ProcessHandle> waitForProcesses(int count) {
            return Assertions.assertTimeoutPreemptively(TIMEOUT, () -> {
                while (output.toString(StandardCharsets.UTF_8).chars().filter(c -> c == '\n').count() < count) {
                    Thread.sleep(20);
                }
                return output.toString(StandardCharsets.UTF_8).lines()
                        .map(line -> ProcessHandle.of(Long.parseLong(line.trim())).orElseThrow())
                        .toList();
            });
        }
    }

    @Test
    void runToolTest() {
        ExternalProcessTask task = new ExternalProcessTask(ToolStub.getCommand("exit", "3"), null);
        Result<? extends ExternalProcessOutput> result = task.run(new BasicProgressMonitor<>());
        Assertions.assertTrue(result.isSuccess());
        Assertions.assertEquals(3, result.getPayload().getReturnCode());
        Assertions.assertEquals("output", result.getPayload().getStdoutString());
    }

    @Test
    void runMissingToolTest() {
        ExternalProcessTask task = new ExternalProcessTask(List.of("missing-tool-" + System.nanoTime()), null);
        Result<? extends ExternalProcessOutput> result = task.run(new BasicProgressMonitor<>());
        Assertions.assertTrue(result.isFailure());
        Assertions.assertNotNull(result.getCause());
    }

    @Test
    void cancelToolTest() throws Exception {
        ExternalProcessTask task = new ExternalProcessTask(ToolStub.getCommand("spawn"), null);
        CancellableMonitor monitor = new CancellableMonitor();
        CompletableFuture<Result<? extends ExternalProcessOutput>> future = CompletableFuture.supplyAsync(
                () -> task.run(monitor));

        List<ProcessHandle> processes = monitor.waitForProcesses(2);
        monitor.cancel();
        // The child shares the tool's output, so the task finishes only once both are killed
        Result<? extends ExternalProcessOutput> result = future.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS);
        Assertions.assertTrue(result.isCancel());
        waitForExit(processes);
    }

    @Test
    void killRunningProcessesTest() throws Exception {
        ExternalProcessTask task = new ExternalProcessTask(ToolStub.getCommand("spawn"), null);
        CancellableMonitor monitor = new CancellableMonitor();
        CompletableFuture<Result<? extends ExternalProcessOutput>> future = CompletableFuture.supplyAsync(
                () -> task.run(monitor));

        List<ProcessHandle> processes = monitor.waitForProcesses(2);
        ExternalProcessTask.killRunningProcesses();
        // The child shares the tool's output, so the task finishes only once both are killed
        future.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS);
        processes.forEach(process -> Assertions.assertFalse(process.isAlive()));
    }

    private static void waitForExit(List<ProcessHandle> processes) {
        Assertions.assertTimeoutPreemptively(TIMEOUT, () -> {
            for (ProcessHandle process : processes) {
                process.onExit().join();
            }
        });
    }

}
