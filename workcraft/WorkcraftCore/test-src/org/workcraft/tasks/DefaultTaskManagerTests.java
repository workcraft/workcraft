package org.workcraft.tasks;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.time.Duration;

class DefaultTaskManagerTests {

    private static final Task<Object> FAILING_TASK = monitor -> {
        throw new IllegalStateException("Task error");
    };

    @Test
    void executeThrowingTaskTest() {
        DefaultTaskManager taskManager = new DefaultTaskManager();
        BasicProgressMonitor<Object> monitor = new BasicProgressMonitor<>();
        Result<?> result = taskManager.execute(FAILING_TASK, "Failing task", monitor);
        Assertions.assertTrue(result.isFailure());
        Assertions.assertInstanceOf(IllegalStateException.class, result.getCause());
        Assertions.assertSame(result, monitor.waitResult());
    }

    @Test
    void queueThrowingTaskTest() {
        DefaultTaskManager taskManager = new DefaultTaskManager();
        BasicProgressMonitor<Object> monitor = new BasicProgressMonitor<>();
        taskManager.queue(FAILING_TASK, "Failing task", monitor);
        Result<?> result = Assertions.assertTimeoutPreemptively(Duration.ofSeconds(5), monitor::waitResult);
        Assertions.assertTrue(result.isFailure());
    }

    @Test
    void interruptedWaitTest() {
        Thread.currentThread().interrupt();
        Assertions.assertNull(new BasicProgressMonitor<>().waitResult());
    }

    // Stands for a change on another thread, as tasks start on their own threads
    @Test
    void addObserverWhileTaskStartsTest() {
        DefaultTaskManager taskManager = new DefaultTaskManager();
        taskManager.addObserver(new TaskMonitor() {
            @Override
            public <T> ProgressMonitor<T> taskStarting(String description) {
                taskManager.addObserver(this);
                return new BasicProgressMonitor<>();
            }
        });

        Result<?> result = taskManager.execute(monitor -> Result.success(), "Task");
        Assertions.assertTrue(result.isSuccess());
    }

}
