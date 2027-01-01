package org.workcraft.utils;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.workcraft.tasks.TaskCancelledException;

class ComputeCancellableTests {

    @Test
    void resultOfActionIsReturned() {
        Assertions.assertEquals("done", CommandUtils.computeCancellableOrNull("Test", monitor -> "done"));
    }

    @Test
    void cancelledActionGivesNoResult() {
        Assertions.assertNull(CommandUtils.computeCancellableOrNull("Test", monitor -> {
            throw new TaskCancelledException();
        }));
    }

    @Test
    void exceptionReachesCaller() {
        RuntimeException exception = new IllegalStateException();
        Assertions.assertSame(exception, Assertions.assertThrows(RuntimeException.class,
                () -> CommandUtils.computeCancellableOrNull("Test", monitor -> {
                    throw exception;
                })));
    }

    @Test
    void errorReachesCaller() {
        Error error = new AssertionError();
        Assertions.assertSame(error, Assertions.assertThrows(Error.class,
                () -> CommandUtils.computeCancellableOrNull("Test", monitor -> {
                    throw error;
                })));
    }

}
