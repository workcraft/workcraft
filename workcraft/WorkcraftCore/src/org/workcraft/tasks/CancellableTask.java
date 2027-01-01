package org.workcraft.tasks;

import java.util.function.Function;

/**
 * Work on models, which can be interrupted only by itself, as otherwise it could leave them inconsistent.
 * A cancelled action undoes its changes, if any, and throws TaskCancelledException.
 */
public class CancellableTask<T> implements Task<T> {

    private final Function<ProgressMonitor<?>, T> action;

    public CancellableTask(Function<ProgressMonitor<?>, T> action) {
        this.action = action;
    }

    @Override
    public Result<? extends T> run(ProgressMonitor<? super T> monitor) {
        try {
            return Result.success(action.apply(monitor));
        } catch (TaskCancelledException e) {
            return Result.cancel();
        } catch (RuntimeException | Error e) {
            // Also errors, as the progress dialog stays open if the task does not return a result
            return Result.exception(e);
        }
    }

}
