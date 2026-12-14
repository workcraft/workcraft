package org.workcraft.plugins.fsm;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.workcraft.Framework;
import org.workcraft.dom.visual.Positioning;
import org.workcraft.exceptions.DeserialisationException;
import org.workcraft.exceptions.SerialisationException;
import org.workcraft.utils.WorkUtils;
import org.workcraft.utils.WorkspaceUtils;
import org.workcraft.workspace.ModelEntry;
import org.workcraft.workspace.WorkspaceEntry;

import java.awt.Color;
import java.io.File;
import java.nio.file.Path;
import java.util.Set;
import java.util.stream.Collectors;

class FsmSaveLoadTests {

    @BeforeAll
    static void init() {
        Framework framework = Framework.getInstance();
        framework.init();
        framework.resetConfig();
    }

    @Test
    void testSaveLoadRoundTrip(@TempDir Path tempDir) throws SerialisationException, DeserialisationException {
        Framework framework = Framework.getInstance();
        VisualFsm src = FsmTestUtils.createCycle();
        VisualState s1 = src.getVisualComponentByMathReference("s1", VisualState.class);
        s1.getReferencedComponent().setFinal(true);
        s1.setInitialMarkerPositioning(Positioning.LEFT);
        VisualEvent epsilon = FsmTestUtils.connect(src, s1, s1, null);
        epsilon.setLabelColor(Color.RED);
        WorkspaceEntry srcWe = FsmTestUtils.createWork(src, "round-trip");

        File file = tempDir.resolve("round-trip.fsm.work").toFile();
        framework.saveWork(srcWe, file);
        ModelEntry dstMe = WorkUtils.loadModel(file);

        Fsm srcFsm = WorkspaceUtils.getAs(srcWe, Fsm.class);
        Fsm dstFsm = dstMe.getAs(Fsm.class);
        Assertions.assertEquals(srcFsm.getStates().size(), dstFsm.getStates().size());
        Assertions.assertEquals(4, dstFsm.getEvents().size());
        Assertions.assertEquals(Set.of("a", "b", "c"), dstFsm.getSymbols().stream()
                .map(dstFsm::getNodeReference).collect(Collectors.toSet()));

        Assertions.assertEquals(describe(srcFsm), describe(dstFsm));
        Assertions.assertEquals("s0", dstFsm.getNodeReference(dstFsm.getInitialState()));
        Assertions.assertTrue(((State) dstFsm.getNodeByReference("s1")).isFinal());

        VisualFsm dst = dstMe.getAs(VisualFsm.class);
        VisualState dstS1 = dst.getVisualComponentByMathReference("s1", VisualState.class);
        Assertions.assertEquals(Positioning.LEFT, dstS1.getInitialMarkerPositioning());
        Assertions.assertEquals(1, dst.getVisualEvents().stream().filter(e -> Color.RED.equals(e.getLabelColor())).count());

        framework.closeWork(srcWe);
    }

    private Set<String> describe(Fsm fsm) {
        return fsm.getEvents().stream().map(e -> fsm.getNodeReference(e.getFirst()) + " -"
                + (e.getSymbol() == null ? "" : fsm.getNodeReference(e.getSymbol())) + "-> "
                + fsm.getNodeReference(e.getSecond())).collect(Collectors.toSet());
    }

}
