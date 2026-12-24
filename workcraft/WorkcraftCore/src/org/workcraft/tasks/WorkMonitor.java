package org.workcraft.tasks;

import org.workcraft.workspace.WorkspaceEntry;

/**
 * Wraps the caller's monitor of a task started for a work. Once the tasks of the work are cancelled
 * (e.g. the work is closed), cancellation is requested and the caller sees a CANCEL result,
 * so its result handler does not act on a closed work.
 */
class WorkMonitor<T> extends ProgressMonitorArray<T> {

    private final WorkspaceEntry we;
    private final boolean holdable;
    private volatile boolean cancelled = false;
    private boolean held = false;

    WorkMonitor(WorkspaceEntry we, ProgressMonitor<? super T> observer, boolean holdable) {
        this.we = we;
        this.holdable = holdable;
        if (observer != null) {
            add(observer);
        }
    }

    WorkspaceEntry getWorkspaceEntry() {
        return we;
    }

    void cancel() {
        cancelled = true;
    }

    synchronized void hold() {
        held = holdable;
    }

    synchronized void release() {
        held = false;
        notifyAll();
    }

    private synchronized void waitRelease() {
        try {
            while (held) {
                wait();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public boolean isCancelRequested() {
        return cancelled || super.isCancelRequested();
    }

    @Override
    public void isFinished(Result<? extends T> result) {
        waitRelease();
        super.isFinished(cancelled ? Result.cancel() : result);
    }

}
