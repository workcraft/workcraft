package org.workcraft.tasks;

import java.util.concurrent.CountDownLatch;

public class BasicProgressMonitor<T> implements ProgressMonitor<T> {
    private final CountDownLatch finished = new CountDownLatch(1);
    private Result<? extends T> result = null;

    @Override
    public boolean isCancelRequested() {
        return false;
    }

    @Override
    public void setDetails(String details) {
    }

    @Override
    public void progressUpdate(double completion) {
    }

    @Override
    public void stdout(byte[] data) {
    }

    @Override
    public void stderr(byte[] data) {
    }

    @Override
    public void isFinished(Result<? extends T> result) {
        this.result = result;
        finished.countDown();
    }

    public final Result<? extends T> waitResult() {
        try {
            finished.await();
            return result;
        } catch (InterruptedException e) {
            return null;
        }
    }

}
