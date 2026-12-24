package org.workcraft.plugins.shutters;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.workcraft.Framework;
import org.workcraft.plugins.petri.Petri;
import org.workcraft.plugins.petri.PetriDescriptor;
import org.workcraft.plugins.shutters.tasks.ShuttersOutput;
import org.workcraft.plugins.shutters.tasks.ShuttersTask;
import org.workcraft.tasks.BasicProgressMonitor;
import org.workcraft.tasks.Result;
import org.workcraft.workspace.ModelEntry;
import org.workcraft.workspace.WorkspaceEntry;

import java.io.File;

/**
 * A memento captured by others, e.g. by the simulation tool, must not be restored by a task that ends meanwhile.
 */
class CapturedMementoTests {

    // Java fails on the arguments of Shutters
    private static final String FAILING_TOOL = ProcessHandle.current().info().command().orElseThrow();

    @TempDir
    private File dir;

    private WorkspaceEntry we;
    private String shuttersCommand;
    private String espressoCommand;

    @BeforeAll
    static void init() {
        Framework.getInstance().init();
    }

    @BeforeEach
    void setUp() {
        shuttersCommand = ShuttersSettings.getShuttersCommand();
        espressoCommand = ShuttersSettings.getEspressoCommand();
        ShuttersSettings.setShuttersCommand(FAILING_TOOL);
        ShuttersSettings.setEspressoCommand(FAILING_TOOL);
        we = Framework.getInstance().createWork(new ModelEntry(new PetriDescriptor(), new Petri()), "captured");
        we.captureMemento();
    }

    @AfterEach
    void restoreSettings() {
        ShuttersSettings.setShuttersCommand(shuttersCommand);
        ShuttersSettings.setEspressoCommand(espressoCommand);
    }

    @Test
    void testShuttersWithoutEspresso() {
        ShuttersSettings.setEspressoCommand(new File(dir, "espresso-missing").getAbsolutePath());
        Assertions.assertTrue(runTask(false).isFailure());
    }

    @Test
    void testShuttersFailure() {
        Assertions.assertTrue(runTask(false).isFailure());
    }

    @Test
    void testShuttersCancel() {
        Assertions.assertTrue(runTask(true).isCancel());
    }

    private Result<? extends ShuttersOutput> runTask(boolean cancel) {
        ModelEntry me = we.getModelEntry();
        Result<? extends ShuttersOutput> result = new ShuttersTask(we, dir).run(new BasicProgressMonitor<>() {
            @Override
            public boolean isCancelRequested() {
                return cancel;
            }
        });

        Assertions.assertSame(me, we.getModelEntry());
        return result;
    }

}
