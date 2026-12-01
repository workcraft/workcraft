package org.workcraft.tasks;

import org.workcraft.workspace.WorkspaceEntry;

import java.util.Collection;
import java.util.function.Supplier;

public interface TaskManager {
    void addObserver(TaskMonitor observer);
    void removeObserver(TaskMonitor observer);
    <T> Result<? extends T> execute(Task<T> task, String description);
    <T> Result<? extends T> execute(Task<T> task, String description, ProgressMonitor<? super T> monitor);
    <T> void queue(Task<T> task, String description);
    <T> void queue(Task<T> task, String description, ProgressMonitor<? super T> monitor);

    /**
     * Runs the action so that the tasks it starts (and their subtasks) are tracked as using the given work.
     * Commands are run this way by CommandUtils; use it for code that starts tasks outside a command.
     */
    <R> R callForWork(WorkspaceEntry we, Supplier<R> action);

    Collection<WorkspaceEntry> getBusyWorks();

    /**
     * Adds a listener called, on any thread, whenever a task using a work starts or finishes.
     */
    void addBusyWorksListener(Runnable listener);

    /**
     * Requests cancellation of the tasks using the given work; their monitors then get a CANCEL result.
     */
    void cancelTasks(WorkspaceEntry we);
}
