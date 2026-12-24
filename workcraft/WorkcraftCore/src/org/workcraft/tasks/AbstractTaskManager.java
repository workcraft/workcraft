package org.workcraft.tasks;

import org.workcraft.workspace.WorkspaceEntry;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.Supplier;

public abstract class AbstractTaskManager implements TaskManager {

    public final TaskObserverList taskObserverList = new TaskObserverList();

    // Work of the command or task running on this thread; tasks started meanwhile use it
    private static final ThreadLocal<WorkspaceEntry> CURRENT_WORK = new ThreadLocal<>();

    private final List<WorkMonitor<?>> workMonitors = new ArrayList<>();
    private final List<Runnable> busyWorksListeners = new CopyOnWriteArrayList<>();

    public static class TaskObserverList extends CopyOnWriteArrayList<TaskMonitor> implements TaskMonitor {
        @Override
        public <T> ProgressMonitorArray<T> taskStarting(String description) {
            ProgressMonitorArray<T> l = new ProgressMonitorArray<>();
            for (TaskMonitor obs : this) {
                l.add(obs.taskStarting(description));
            }
            return l;
        }
    }

    @Override
    public final void addObserver(TaskMonitor observer) {
        taskObserverList.add(observer);
    }

    @Override
    public final void removeObserver(TaskMonitor observer) {
        taskObserverList.remove(observer);
    }

    @Override
    public final <T> Result<? extends T> execute(Task<T> task, String description) {
        return execute(task, description, null);
    }

    @Override
    public final <T> Result<? extends T> execute(Task<T> task, String description, ProgressMonitor<? super T> observer) {
        WorkspaceEntry we = CURRENT_WORK.get();
        if (we == null) {
            return rawExecute(task, description, observer);
        }
        // Holding the result of a subtask would stall its parent
        WorkMonitor<T> workMonitor = startWorkMonitor(we, observer, false);
        try {
            return rawExecute(task, description, workMonitor);
        } finally {
            stopWorkMonitor(workMonitor);
        }
    }

    @Override
    public final <T> void queue(final Task<T> task, final String description) {
        queue(task, description, null);
    }

    @Override
    public final <T> void queue(final Task<T> task, final String description, final ProgressMonitor<? super T> observer) {
        WorkspaceEntry we = CURRENT_WORK.get();
        Thread thread;
        if (we == null) {
            thread = new Thread(() -> rawExecute(task, description, observer));
        } else {
            // Register before the thread starts, so the work is busy as soon as queue returns
            WorkMonitor<T> workMonitor = startWorkMonitor(we, observer, true);
            thread = new Thread(() -> {
                CURRENT_WORK.set(we);
                try {
                    rawExecute(task, description, workMonitor);
                } finally {
                    stopWorkMonitor(workMonitor);
                }
            });
        }
        thread.start();
    }

    @Override
    public final <R> R callForWork(WorkspaceEntry we, Supplier<R> action) {
        WorkspaceEntry previousWe = CURRENT_WORK.get();
        CURRENT_WORK.set(we);
        try {
            return action.get();
        } finally {
            CURRENT_WORK.set(previousWe);
        }
    }

    @Override
    public final Collection<WorkspaceEntry> getBusyWorks() {
        Collection<WorkspaceEntry> result = new LinkedHashSet<>();
        synchronized (workMonitors) {
            for (WorkMonitor<?> workMonitor : workMonitors) {
                result.add(workMonitor.getWorkspaceEntry());
            }
        }
        return result;
    }

    @Override
    public final void addBusyWorksListener(Runnable listener) {
        busyWorksListeners.add(listener);
    }

    @Override
    public final void cancelTasks(WorkspaceEntry we) {
        forEachWorkMonitor(Collections.singleton(we), WorkMonitor::cancel);
    }

    @Override
    public final void holdResults(Collection<WorkspaceEntry> wes) {
        forEachWorkMonitor(wes, WorkMonitor::hold);
    }

    @Override
    public final void releaseResults(Collection<WorkspaceEntry> wes) {
        forEachWorkMonitor(wes, WorkMonitor::release);
    }

    private void forEachWorkMonitor(Collection<WorkspaceEntry> wes, Consumer<WorkMonitor<?>> action) {
        synchronized (workMonitors) {
            for (WorkMonitor<?> workMonitor : workMonitors) {
                if (wes.contains(workMonitor.getWorkspaceEntry())) {
                    action.accept(workMonitor);
                }
            }
        }
    }

    private <T> WorkMonitor<T> startWorkMonitor(WorkspaceEntry we, ProgressMonitor<? super T> observer,
            boolean holdable) {

        WorkMonitor<T> workMonitor = new WorkMonitor<>(we, observer, holdable);
        synchronized (workMonitors) {
            workMonitors.add(workMonitor);
        }
        busyWorksListeners.forEach(Runnable::run);
        return workMonitor;
    }

    private void stopWorkMonitor(WorkMonitor<?> workMonitor) {
        synchronized (workMonitors) {
            workMonitors.remove(workMonitor);
        }
        busyWorksListeners.forEach(Runnable::run);
    }

    public abstract <T> Result<? extends T> rawExecute(Task<T> task, String description, ProgressMonitor<? super T> observer);

}
