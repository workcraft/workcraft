package org.workcraft.plugins.msfsm;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.workcraft.Framework;
import org.workcraft.plugins.msfsm.tasks.ConversionTask;
import org.workcraft.plugins.petri.Petri;
import org.workcraft.plugins.petri.PetriDescriptor;
import org.workcraft.tasks.BasicProgressMonitor;
import org.workcraft.workspace.ModelEntry;
import org.workcraft.workspace.WorkspaceEntry;

import java.io.File;

class CapturedMementoTests {

    /**
     * A memento captured by others, e.g. by the simulation tool, must not be restored by a task that ends meanwhile.
     */
    @Test
    void testConversionFailure(@TempDir File dir) {
        Framework framework = Framework.getInstance();
        framework.init();
        WorkspaceEntry we = framework.createWork(new ModelEntry(new PetriDescriptor(), new Petri()), "captured");
        we.captureMemento();
        ModelEntry me = we.getModelEntry();

        String command = MsfsmSettings.getCommand();
        MsfsmSettings.setCommand(new File(dir, "msfsm-missing").getAbsolutePath());
        try {
            ConversionTask task = new ConversionTask(we, "net.g", null);
            Assertions.assertFalse(task.run(new BasicProgressMonitor<>()).isSuccess());
        } finally {
            MsfsmSettings.setCommand(command);
        }
        Assertions.assertSame(me, we.getModelEntry());
    }

}
