package org.workcraft.gui.tasks;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class TaskControlTests {

    @Test
    void cancelIsIgnoredWhileDisabled() {
        TaskControl taskControl = new TaskControl("Test");
        taskControl.setCancelEnabled(false);
        taskControl.cancel();
        Assertions.assertFalse(taskControl.isCancelRequested());

        taskControl.setCancelEnabled(true);
        taskControl.cancel();
        Assertions.assertTrue(taskControl.isCancelRequested());
    }

}
