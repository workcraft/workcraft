package org.workcraft.tasks;

import org.workcraft.workspace.WorkspaceEntry;

/**
 * Wraps the caller's monitor of a task started for a work. Once the tasks of the work are cancelled
 * (e.g. the work is closed), cancellation is requested and the caller sees a CANCEL result,
 * so its result handler does not act on a closed work.
 */
class WorkMonitor<T> implements ProgressMonitor<T> {

    private final WorkspaceEntry we;
    private final ProgressMonitor<? super T> observer;
    private volatile boolean cancelled = false;
    private volatile Result<? extends T> result = null;

    WorkMonitor(WorkspaceEntry we, ProgressMonitor<? super T> observer) {
        this.we = we;
        this.observer = observer;
    }

    WorkspaceEntry getWorkspaceEntry() {
        return we;
    }

    void cancel() {
        cancelled = true;
    }

    @Override
    public boolean isCancelRequested() {
        return cancelled || ((observer != null) && observer.isCancelRequested());
    }

    @Override
    public void setDetails(String details) {
        if (observer != null) {
            observer.setDetails(details);
        }
    }

    @Override
    public void progressUpdate(double completion) {
        if (observer != null) {
            observer.progressUpdate(completion);
        }
    }

    @Override
    public void stdout(byte[] data) {
        if (observer != null) {
            observer.stdout(data);
        }
    }

    @Override
    public void stderr(byte[] data) {
        if (observer != null) {
            observer.stderr(data);
        }
    }

    @Override
    public void isFinished(Result<? extends T> result) {
        Result<? extends T> passedResult = cancelled ? Result.cancel() : result;
        if (observer != null) {
            observer.isFinished(passedResult);
        }
        this.result = passedResult;
    }

    @SuppressWarnings("BusyWait")
    @Override
    public Result<? extends T> waitResult() {
        while (result == null) {
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                return null;
            }
        }
        return result;
    }

}
