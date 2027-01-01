package org.workcraft.tasks;

/**
 * Progress of a cancellable task, reported step by step. The task can be cancelled between the steps.
 */
public class TaskProgress {

    private final ProgressMonitor<?> monitor;
    private int total;
    private int done;

    /**
     * Progress that is not shown and cannot be cancelled, for callers that do not run a task.
     */
    public TaskProgress() {
        this(new BasicProgressMonitor<>());
    }

    public TaskProgress(ProgressMonitor<?> monitor) {
        this.monitor = monitor;
    }

    public void setTotal(int total) {
        this.total = total;
    }

    /**
     * To be called before each step. Throws TaskCancelledException if cancellation is requested.
     */
    public void step() {
        checkCancelled();
        if (total > 0) {
            monitor.progressUpdate((double) done / total);
        }
        done++;
    }

    public void checkCancelled() {
        if (monitor.isCancelRequested()) {
            throw new TaskCancelledException();
        }
    }

}
