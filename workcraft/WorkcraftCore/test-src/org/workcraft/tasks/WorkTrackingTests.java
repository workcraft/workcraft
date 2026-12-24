package org.workcraft.tasks;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.workcraft.workspace.WorkspaceEntry;

import java.time.Duration;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

class WorkTrackingTests {

    private static final Duration TIMEOUT = Duration.ofSeconds(5);
    // Enough for a result that is not held to arrive
    private static final Duration HOLD_CHECK_TIME = Duration.ofMillis(200);

    private final DefaultTaskManager taskManager = new DefaultTaskManager();
    private final CountDownLatch release = new CountDownLatch(1);

    // Succeeds when released or cancelled, so a CANCEL result can only come from the task manager
    private final Task<Object> waitingTask = monitor -> {
        try {
            boolean released = false;
            while (!released && !monitor.isCancelRequested()) {
                released = release.await(10, TimeUnit.MILLISECONDS);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return Result.success();
    };

    private void queueForWork(WorkspaceEntry we, Task<Object> task, ProgressMonitor<Object> monitor) {
        taskManager.callForWork(we, () -> {
            taskManager.queue(task, "Test task", monitor);
            return null;
        });
    }

    private static void waitUntil(BooleanSupplier condition) {
        Assertions.assertTimeoutPreemptively(TIMEOUT, () -> {
            while (!condition.getAsBoolean()) {
                Thread.sleep(10);
            }
        });
    }

    @Test
    void queuedTaskMarksWorkBusyTest() {
        WorkspaceEntry we = new WorkspaceEntry();
        BasicProgressMonitor<Object> monitor = new BasicProgressMonitor<>();
        queueForWork(we, waitingTask, monitor);
        Assertions.assertEquals(Set.of(we), Set.copyOf(taskManager.getBusyWorks()));

        release.countDown();
        Result<?> result = Assertions.assertTimeoutPreemptively(TIMEOUT, monitor::waitResult);
        Assertions.assertTrue(result.isSuccess());
        waitUntil(() -> taskManager.getBusyWorks().isEmpty());
    }

    @Test
    void taskOutsideWorkNotTrackedTest() {
        BasicProgressMonitor<Object> monitor = new BasicProgressMonitor<>();
        taskManager.queue(waitingTask, "Test task", monitor);
        Assertions.assertTrue(taskManager.getBusyWorks().isEmpty());

        release.countDown();
        Assertions.assertTimeoutPreemptively(TIMEOUT, monitor::waitResult);
    }

    @Test
    void cancelTasksForcesCancelResultTest() {
        WorkspaceEntry we = new WorkspaceEntry();
        WorkspaceEntry otherWe = new WorkspaceEntry();
        BasicProgressMonitor<Object> monitor = new BasicProgressMonitor<>();
        BasicProgressMonitor<Object> otherMonitor = new BasicProgressMonitor<>();
        queueForWork(we, waitingTask, monitor);
        queueForWork(otherWe, waitingTask, otherMonitor);

        taskManager.cancelTasks(we);
        Result<?> result = Assertions.assertTimeoutPreemptively(TIMEOUT, monitor::waitResult);
        Assertions.assertTrue(result.isCancel());
        waitUntil(() -> !taskManager.getBusyWorks().contains(we));
        Assertions.assertTrue(taskManager.getBusyWorks().contains(otherWe));

        release.countDown();
        Result<?> otherResult = Assertions.assertTimeoutPreemptively(TIMEOUT, otherMonitor::waitResult);
        Assertions.assertTrue(otherResult.isSuccess());
    }

    private static void assertResultHeld(BasicProgressMonitor<Object> monitor) {
        Assertions.assertThrows(AssertionError.class,
                () -> Assertions.assertTimeoutPreemptively(HOLD_CHECK_TIME, monitor::waitResult));
    }

    @Test
    void heldResultDeliveredOnReleaseTest() {
        WorkspaceEntry we = new WorkspaceEntry();
        BasicProgressMonitor<Object> monitor = new BasicProgressMonitor<>();
        queueForWork(we, waitingTask, monitor);
        taskManager.holdResults(Set.of(we));
        release.countDown();
        assertResultHeld(monitor);
        Assertions.assertEquals(Set.of(we), Set.copyOf(taskManager.getBusyWorks()));

        taskManager.releaseResults(Set.of(we));
        Result<?> result = Assertions.assertTimeoutPreemptively(TIMEOUT, monitor::waitResult);
        Assertions.assertTrue(result.isSuccess());
        waitUntil(() -> taskManager.getBusyWorks().isEmpty());
    }

    @Test
    void heldResultDroppedOnCancelTest() {
        WorkspaceEntry we = new WorkspaceEntry();
        BasicProgressMonitor<Object> monitor = new BasicProgressMonitor<>();
        queueForWork(we, waitingTask, monitor);
        taskManager.holdResults(Set.of(we));
        release.countDown();
        assertResultHeld(monitor);

        taskManager.cancelTasks(we);
        taskManager.releaseResults(Set.of(we));
        Result<?> result = Assertions.assertTimeoutPreemptively(TIMEOUT, monitor::waitResult);
        Assertions.assertTrue(result.isCancel());
    }

    @Test
    void heldTaskWithSubtaskFinishesForObserversTest() throws InterruptedException {
        CountDownLatch started = new CountDownLatch(2);
        CountDownLatch finished = new CountDownLatch(2);
        taskManager.addObserver(new TaskMonitor() {
            @Override
            public <T> ProgressMonitor<T> taskStarting(String description) {
                started.countDown();
                return new BasicProgressMonitor<>() {
                    @Override
                    public void isFinished(Result<? extends T> result) {
                        finished.countDown();
                    }
                };
            }
        });

        WorkspaceEntry we = new WorkspaceEntry();
        BasicProgressMonitor<Object> monitor = new BasicProgressMonitor<>();
        Task<Object> chainTask = chainMonitor -> taskManager.execute(waitingTask, "Subtask");
        queueForWork(we, chainTask, monitor);
        Assertions.assertTrue(started.await(TIMEOUT.toMillis(), TimeUnit.MILLISECONDS));

        taskManager.holdResults(Set.of(we));
        release.countDown();
        Assertions.assertTrue(finished.await(TIMEOUT.toMillis(), TimeUnit.MILLISECONDS));
        assertResultHeld(monitor);

        taskManager.releaseResults(Set.of(we));
        Assertions.assertTimeoutPreemptively(TIMEOUT, monitor::waitResult);
    }

    @Test
    void holdSkipsOtherWorksAndLaterTasksTest() {
        WorkspaceEntry we = new WorkspaceEntry();
        BasicProgressMonitor<Object> otherMonitor = new BasicProgressMonitor<>();
        BasicProgressMonitor<Object> laterMonitor = new BasicProgressMonitor<>();
        queueForWork(new WorkspaceEntry(), waitingTask, otherMonitor);
        taskManager.holdResults(Set.of(we));
        queueForWork(we, waitingTask, laterMonitor);
        release.countDown();
        Assertions.assertTimeoutPreemptively(TIMEOUT, otherMonitor::waitResult);
        Assertions.assertTimeoutPreemptively(TIMEOUT, laterMonitor::waitResult);
    }

    @Test
    void observerCancelReachesTaskTest() {
        ProgressMonitor<Object> observer = new BasicProgressMonitor<>() {
            @Override
            public boolean isCancelRequested() {
                return true;
            }
        };

        Task<Object> task = monitor -> monitor.isCancelRequested() ? Result.cancel() : Result.success();
        Result<?> result = taskManager.callForWork(new WorkspaceEntry(),
                () -> taskManager.execute(task, "Test task", observer));

        Assertions.assertTrue(result.isCancel());
    }

    @Test
    void finishedTaskLeavesOtherWorkBusyTest() {
        WorkspaceEntry we = new WorkspaceEntry();
        WorkspaceEntry otherWe = new WorkspaceEntry();
        queueForWork(we, waitingTask, null);
        taskManager.callForWork(otherWe, () -> taskManager.execute(monitor -> Result.success(), "Other task"));
        Assertions.assertEquals(Set.of(we), Set.copyOf(taskManager.getBusyWorks()));
        release.countDown();
    }

    @Test
    void subtaskInheritsWorkTest() throws InterruptedException {
        WorkspaceEntry we = new WorkspaceEntry();
        BasicProgressMonitor<Object> subtaskMonitor = new BasicProgressMonitor<>();
        CountDownLatch subtaskStarted = new CountDownLatch(1);
        Task<Object> subtask = monitor -> {
            subtaskStarted.countDown();
            return waitingTask.run(monitor);
        };

        // The subtask monitor does not forward cancellation of the parent, so only tracking can cancel it
        Task<Object> chainTask = monitor -> taskManager.execute(subtask, "Subtask", subtaskMonitor);
        queueForWork(we, chainTask, new BasicProgressMonitor<>());
        Assertions.assertTrue(subtaskStarted.await(TIMEOUT.toMillis(), TimeUnit.MILLISECONDS));

        taskManager.cancelTasks(we);
        Result<?> subtaskResult = Assertions.assertTimeoutPreemptively(TIMEOUT, subtaskMonitor::waitResult);
        Assertions.assertTrue(subtaskResult.isCancel());
    }

}
