package org.workcraft.plugins.mpsat_synthesis;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.workcraft.Framework;
import org.workcraft.plugins.mpsat_synthesis.tasks.MpsatOutput;
import org.workcraft.plugins.mpsat_synthesis.tasks.SynthesisChainOutput;
import org.workcraft.plugins.mpsat_synthesis.tasks.SynthesisChainResultHandlingMonitor;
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
        MpsatSynthesisSettings.setOpenSynthesisStg(false);
        MpsatOutput mpsatOutput = new MpsatOutput(new ExternalProcessOutput(0), null, null);
        SynthesisChainOutput chainOutput = new SynthesisChainOutput(null, Result.success(mpsatOutput),
                SynthesisMode.TECHNOLOGY_MAPPING);

        SynthesisChainResultHandlingMonitor monitor = new SynthesisChainResultHandlingMonitor(
                new WorkspaceEntry(), List.of());

        Assertions.assertNull(monitor.handle(Result.success(chainOutput)));
    }

}
