package org.workcraft.plugins.fst;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.workcraft.Framework;
import org.workcraft.dom.Container;
import org.workcraft.dom.hierarchy.NamespaceHelper;
import org.workcraft.dom.visual.VisualGroup;
import org.workcraft.exceptions.InvalidConnectionException;
import org.workcraft.plugins.fsm.State;
import org.workcraft.plugins.fsm.VisualState;
import org.workcraft.plugins.fst.tools.FstSimulationTool;
import org.workcraft.workspace.ModelEntry;
import org.workcraft.workspace.WorkspaceEntry;

class SimulationToolTests {

    @BeforeAll
    static void init() {
        Framework.getInstance().init();
    }

    private State createEvent(VisualFst fst, Container container) throws InvalidConnectionException {
        Container mathContainer = NamespaceHelper.getMathContainer(fst, container);
        State state1 = fst.getMathModel().createNode(null, mathContainer, State.class);
        State state2 = fst.getMathModel().createNode(null, mathContainer, State.class);
        VisualState visualState1 = fst.createVisualComponent(state1, VisualState.class, container);
        VisualState visualState2 = fst.createVisualComponent(state2, VisualState.class, container);
        fst.connect(visualState1, visualState2);
        return state1;
    }

    private FstSimulationTool createTool(VisualFst fst) {
        WorkspaceEntry we = Framework.getInstance().createWork(new ModelEntry(new FstDescriptor(), fst), null);
        FstSimulationTool tool = new FstSimulationTool();
        tool.generateUnderlyingModel(we);
        return tool;
    }

    @Test
    void testGroupExcitation() throws InvalidConnectionException {
        VisualFst fst = new VisualFst(new Fst());
        VisualGroup excitedGroup = new VisualGroup();
        fst.getRoot().add(excitedGroup);
        State source = createEvent(fst, excitedGroup);
        VisualGroup notExcitedGroup = new VisualGroup();
        fst.getRoot().add(notExcitedGroup);
        createEvent(fst, notExcitedGroup);
        source.setInitial(true);
        FstSimulationTool tool = createTool(fst);

        Assertions.assertTrue(tool.isContainerExcited(fst, excitedGroup));
        Assertions.assertFalse(tool.isContainerExcited(fst, notExcitedGroup));
    }

    @Test
    void testNestedGroupExcitation() throws InvalidConnectionException {
        VisualFst fst = new VisualFst(new Fst());
        VisualGroup outerGroup = new VisualGroup();
        fst.getRoot().add(outerGroup);
        VisualGroup innerGroup = new VisualGroup();
        outerGroup.add(innerGroup);
        State source = createEvent(fst, innerGroup);
        source.setInitial(true);
        FstSimulationTool tool = createTool(fst);

        Assertions.assertTrue(tool.isContainerExcited(fst, innerGroup));
        Assertions.assertTrue(tool.isContainerExcited(fst, outerGroup));
    }

    @Test
    void testExcitationIsCached() throws InvalidConnectionException {
        VisualFst fst = new VisualFst(new Fst());
        VisualGroup group = new VisualGroup();
        fst.getRoot().add(group);
        State source = createEvent(fst, group);
        source.setInitial(true);
        FstSimulationTool tool = createTool(fst);

        Assertions.assertTrue(tool.isContainerExcited(fst, group));

        tool.getUnderlyingModel().getPlaces().forEach(place -> place.setTokens(0));
        Assertions.assertTrue(tool.getEnabledUnderlyingNodes().isEmpty());

        // The cached result is returned until it is cleared by a step or reset
        Assertions.assertTrue(tool.isContainerExcited(fst, group));
    }

}
