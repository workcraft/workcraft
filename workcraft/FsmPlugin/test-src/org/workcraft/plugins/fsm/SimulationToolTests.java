package org.workcraft.plugins.fsm;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.workcraft.Framework;
import org.workcraft.dom.Container;
import org.workcraft.dom.hierarchy.NamespaceHelper;
import org.workcraft.dom.visual.VisualGroup;
import org.workcraft.dom.visual.VisualPage;
import org.workcraft.exceptions.InvalidConnectionException;
import org.workcraft.plugins.fsm.tools.FsmSimulationTool;
import org.workcraft.workspace.ModelEntry;
import org.workcraft.workspace.WorkspaceEntry;

class SimulationToolTests {

    @BeforeAll
    static void init() {
        Framework.getInstance().init();
    }

    private State createEvent(VisualFsm fsm, Container container) throws InvalidConnectionException {
        Container mathContainer = NamespaceHelper.getMathContainer(fsm, container);
        State state1 = fsm.getMathModel().createNode(null, mathContainer, State.class);
        State state2 = fsm.getMathModel().createNode(null, mathContainer, State.class);
        VisualState visualState1 = fsm.createVisualComponent(state1, VisualState.class, container);
        VisualState visualState2 = fsm.createVisualComponent(state2, VisualState.class, container);
        fsm.connect(visualState1, visualState2);
        return state1;
    }

    private FsmSimulationTool createTool(VisualFsm fsm) {
        WorkspaceEntry we = Framework.getInstance().createWork(new ModelEntry(new FsmDescriptor(), fsm), null);
        FsmSimulationTool tool = new FsmSimulationTool();
        tool.generateUnderlyingModel(we);
        return tool;
    }

    @Test
    void testPageExcitation() throws InvalidConnectionException {
        VisualFsm fsm = new VisualFsm(new Fsm());
        VisualPage excitedPage = fsm.createVisualPage(fsm.getRoot());
        State source = createEvent(fsm, excitedPage);
        VisualPage notExcitedPage = fsm.createVisualPage(fsm.getRoot());
        createEvent(fsm, notExcitedPage);
        source.setInitial(true);
        FsmSimulationTool tool = createTool(fsm);

        Assertions.assertTrue(tool.isContainerExcited(fsm, excitedPage));
        Assertions.assertFalse(tool.isContainerExcited(fsm, notExcitedPage));
    }

    @Test
    void testGroupExcitation() throws InvalidConnectionException {
        VisualFsm fsm = new VisualFsm(new Fsm());
        VisualGroup excitedGroup = new VisualGroup();
        fsm.getRoot().add(excitedGroup);
        State source = createEvent(fsm, excitedGroup);
        VisualGroup notExcitedGroup = new VisualGroup();
        fsm.getRoot().add(notExcitedGroup);
        createEvent(fsm, notExcitedGroup);
        source.setInitial(true);
        FsmSimulationTool tool = createTool(fsm);

        Assertions.assertTrue(tool.isContainerExcited(fsm, excitedGroup));
        Assertions.assertFalse(tool.isContainerExcited(fsm, notExcitedGroup));
    }

    @Test
    void testNestedPageExcitation() throws InvalidConnectionException {
        VisualFsm fsm = new VisualFsm(new Fsm());
        VisualPage outerPage = fsm.createVisualPage(fsm.getRoot());
        VisualPage innerPage = fsm.createVisualPage(outerPage);
        State source = createEvent(fsm, innerPage);
        source.setInitial(true);
        FsmSimulationTool tool = createTool(fsm);

        Assertions.assertTrue(tool.isContainerExcited(fsm, innerPage));
        Assertions.assertTrue(tool.isContainerExcited(fsm, outerPage));
    }

    @Test
    void testExcitationIsCached() throws InvalidConnectionException {
        VisualFsm fsm = new VisualFsm(new Fsm());
        VisualPage page = fsm.createVisualPage(fsm.getRoot());
        State source = createEvent(fsm, page);
        source.setInitial(true);
        FsmSimulationTool tool = createTool(fsm);

        Assertions.assertTrue(tool.isContainerExcited(fsm, page));

        tool.getUnderlyingModel().getPlaces().forEach(place -> place.setTokens(0));
        Assertions.assertTrue(tool.getEnabledUnderlyingNodes().isEmpty());

        // The cached result is returned until it is cleared by a step or reset
        Assertions.assertTrue(tool.isContainerExcited(fsm, page));
    }

}
