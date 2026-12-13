package org.workcraft.plugins.petrify;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.workcraft.Framework;
import org.workcraft.plugins.petrify.tasks.SynthesisOutput;
import org.workcraft.plugins.petrify.tasks.SynthesisResultHandlingMonitor;
import org.workcraft.tasks.ExternalProcessOutput;
import org.workcraft.tasks.Result;
import org.workcraft.workspace.WorkspaceEntry;

import java.util.List;

class SynthesisResultTests {

    @BeforeAll
    static void init() {
        Framework.getInstance().init();
    }

    @Test
    void testTechnologyMappingWithoutCircuit() {
        PetrifySettings.setOpenSynthesisStg(false);
        SynthesisOutput output = new SynthesisOutput(new ExternalProcessOutput(0), null, null);
        SynthesisResultHandlingMonitor monitor = new SynthesisResultHandlingMonitor(new WorkspaceEntry(),
                List.of(), false, false, false, false, true);

        Assertions.assertNull(monitor.handle(Result.success(output)));
    }

}
