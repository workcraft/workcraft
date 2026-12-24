package org.workcraft.plugins.shutters;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.workcraft.Framework;
import org.workcraft.plugins.shutters.tasks.ShuttersOutput;
import org.workcraft.plugins.shutters.tasks.ShuttersTask;
import org.workcraft.tasks.BasicProgressMonitor;
import org.workcraft.tasks.Result;
import org.workcraft.workspace.WorkspaceEntry;

import java.io.File;

class ShuttersTaskTests {

    private String shuttersCommand;
    private String espressoCommand;

    @BeforeAll
    static void init() {
        Framework.getInstance().init();
    }

    @BeforeEach
    void saveSettings() {
        shuttersCommand = ShuttersSettings.getShuttersCommand();
        espressoCommand = ShuttersSettings.getEspressoCommand();
    }

    @AfterEach
    void restoreSettings() {
        ShuttersSettings.setShuttersCommand(shuttersCommand);
        ShuttersSettings.setEspressoCommand(espressoCommand);
    }

    @Test
    void testMissingEspresso(@TempDir File dir) {
        ShuttersSettings.setShuttersCommand(new File(dir, "shutters-missing").getAbsolutePath());
        ShuttersSettings.setEspressoCommand(new File(dir, "espresso-missing").getAbsolutePath());
        ShuttersTask task = new ShuttersTask(new WorkspaceEntry(), dir);

        Result<? extends ShuttersOutput> result = task.run(new BasicProgressMonitor<>());

        Assertions.assertTrue(result.isFailure());
        Assertions.assertEquals("Espresso is not present.", result.getPayload().getError());
        Assertions.assertEquals("Shutters error", result.getPayload().getStdout());
    }

    @Test
    void testMissingShutters(@TempDir File dir) {
        String command = new File(dir, "shutters-missing").getAbsolutePath();
        ShuttersSettings.setShuttersCommand(command);
        // Any existing file passes the check for Espresso
        ShuttersSettings.setEspressoCommand(ProcessHandle.current().info().command().orElseThrow());
        ShuttersTask task = new ShuttersTask(new WorkspaceEntry(), dir);

        Result<? extends ShuttersOutput> result = task.run(new BasicProgressMonitor<>());

        Assertions.assertTrue(result.isFailure());
        Assertions.assertTrue(result.getPayload().getError().contains(command));
    }

}
