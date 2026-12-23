package org.workcraft.tasks;

import java.util.ArrayList;
import java.util.List;

public class ProgressMonitorArray<T> implements ProgressMonitor<T> {

    private final List<ProgressMonitor<? super T>> monitors = new ArrayList<>();

    public void add(ProgressMonitor<? super T> monitor) {
        monitors.add(monitor);
    }

    @Override
    public boolean isCancelRequested() {
        boolean requested = false;
        for (ProgressMonitor<? super T> o : monitors) {
            requested |= o.isCancelRequested();
        }
        return requested;
    }

    @Override
    public void stdout(byte[] data) {
        for (ProgressMonitor<? super T> o : monitors) {
            o.stdout(data);
        }
    }

    @Override
    public void setDetails(String details) {
        for (ProgressMonitor<? super T> o : monitors) {
            o.setDetails(details);
        }
    }

    @Override
    public void progressUpdate(double completion) {
        for (ProgressMonitor<? super T> o : monitors) {
            o.progressUpdate(completion);
        }
    }

    @Override
    public void stderr(byte[] data) {
        for (ProgressMonitor<? super T> o : monitors) {
            o.stderr(data);
        }
    }

    @Override
    public void isFinished(Result<? extends T> result) {
        for (ProgressMonitor<? super T> o : monitors) {
            o.isFinished(result);
        }
    }

}
