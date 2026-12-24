package org.workcraft.plugins.shutters;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.workcraft.plugins.shutters.tasks.LtscatOutput;
import org.workcraft.plugins.shutters.tasks.LtscatTask;
import org.workcraft.tasks.BasicProgressMonitor;
import org.workcraft.tasks.Result;

import java.io.File;

class LtscatTaskTests {

    @Test
    void testMissingPythonOrScript(@TempDir File dir) {
        // Without Python the tool cannot be started, with it the script is not found
        LtscatTask task = new LtscatTask(new File(dir, "script-missing.py"));

        Result<? extends LtscatOutput> result = task.run(new BasicProgressMonitor<>());

        Assertions.assertTrue(result.isFailure());
        Assertions.assertFalse(result.getPayload().getError().isEmpty());
    }

}
