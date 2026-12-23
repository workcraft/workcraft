package org.workcraft.utils;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import javax.swing.*;
import java.lang.reflect.InvocationTargetException;
import java.util.concurrent.Semaphore;

class GuiUtilsEdtTests {

    @Test
    void testCallFromOtherThreadRunsOnEdt() {
        Assertions.assertFalse(SwingUtilities.isEventDispatchThread());
        Assertions.assertTrue(GuiUtils.callOnEdt(SwingUtilities::isEventDispatchThread));
    }

    @Test
    void testCallFromEdtRunsDirectly() throws InterruptedException, InvocationTargetException {
        SwingUtilities.invokeAndWait(() -> Assertions.assertEquals("done", GuiUtils.callOnEdt(() -> "done")));
    }

    @Test
    void testRunFromOtherThreadWaitsForAction() {
        boolean[] onEdt = {false};
        GuiUtils.runOnEdt(() -> onEdt[0] = SwingUtilities.isEventDispatchThread());
        Assertions.assertTrue(onEdt[0]);
    }

    @Test
    void testRuntimeExceptionIsPassedToCaller() {
        IllegalArgumentException exception = new IllegalArgumentException();
        Assertions.assertSame(exception, Assertions.assertThrows(IllegalArgumentException.class,
                () -> GuiUtils.runOnEdt(() -> {
                    throw exception;
                })));
    }

    @Test
    void testErrorIsPassedAsCause() {
        AssertionError error = new AssertionError();
        IllegalStateException exception = Assertions.assertThrows(IllegalStateException.class,
                () -> GuiUtils.runOnEdt(() -> {
                    throw error;
                }));

        Assertions.assertSame(error, exception.getCause());
    }

    @Test
    void testInterruptIsKept() {
        // An action that finishes before the caller starts waiting is not interrupted
        Semaphore finish = new Semaphore(0);
        Thread.currentThread().interrupt();
        Assertions.assertThrows(IllegalStateException.class,
                () -> GuiUtils.runOnEdt(finish::acquireUninterruptibly));

        finish.release();
        // Also clears the flag for other tests
        Assertions.assertTrue(Thread.interrupted());
    }

}
