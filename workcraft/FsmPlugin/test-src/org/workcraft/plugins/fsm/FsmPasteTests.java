package org.workcraft.plugins.fsm;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.workcraft.Framework;
import org.workcraft.workspace.WorkspaceEntry;

import java.util.List;

class FsmPasteTests {

    @BeforeAll
    static void init() {
        Framework framework = Framework.getInstance();
        framework.init();
        framework.resetConfig();
    }

    @AfterEach
    void closeWorks() {
        Framework.getInstance().closeAllWorks();
    }

    // States s0 and s1 with s1 initial
    private static WorkspaceEntry createSourceWork() {
        VisualFsm fsm = new VisualFsm(new Fsm());
        FsmTestUtils.createState(fsm, "s0", 0, 0);
        VisualState s1 = FsmTestUtils.createState(fsm, "s1", 4, 0);
        s1.getReferencedComponent().setInitial(true);
        return FsmTestUtils.createWork(fsm, "source");
    }

    private static void copy(WorkspaceEntry we, String... refs) {
        VisualFsm fsm = (VisualFsm) we.getModelEntry().getVisualModel();
        fsm.selectNone();
        for (String ref : refs) {
            fsm.addToSelection(fsm.getVisualComponentByMathReference(ref, VisualState.class));
        }
        we.copy();
    }

    private static List<String> getInitialStateNames(WorkspaceEntry we) {
        Fsm fsm = (Fsm) we.getModelEntry().getMathModel();
        return fsm.getStates().stream()
                .filter(State::isInitial)
                .map(fsm::getNodeReference)
                .toList();
    }

    @Test
    void testPasteIntoNonEmptyWork() {
        copy(createSourceWork(), "s0", "s1");
        VisualFsm fsm = new VisualFsm(new Fsm());
        FsmTestUtils.createState(fsm, "t0", 0, 0);
        WorkspaceEntry we = FsmTestUtils.createWork(fsm, "target");
        we.paste();
        Assertions.assertEquals(List.of("t0"), getInitialStateNames(we));
    }

    @Test
    void testPasteWithoutInitialStateIntoEmptyWork() {
        copy(createSourceWork(), "s0");
        WorkspaceEntry we = FsmTestUtils.createWork(new VisualFsm(new Fsm()), "target");
        we.paste();
        Assertions.assertEquals(List.of("s0"), getInitialStateNames(we));
    }

    @Test
    void testPasteIntoEmptyWorkKeepsInitialState() {
        copy(createSourceWork(), "s0", "s1");
        WorkspaceEntry we = FsmTestUtils.createWork(new VisualFsm(new Fsm()), "target");
        we.paste();
        Assertions.assertEquals(List.of("s1"), getInitialStateNames(we));
    }

}
