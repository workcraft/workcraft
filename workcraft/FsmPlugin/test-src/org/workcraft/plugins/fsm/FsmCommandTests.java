package org.workcraft.plugins.fsm;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.workcraft.Framework;
import org.workcraft.dom.visual.connections.VisualConnection;
import org.workcraft.plugins.fsm.commands.*;
import org.workcraft.plugins.graph.Graph;
import org.workcraft.plugins.graph.VisualGraph;
import org.workcraft.plugins.petri.Petri;
import org.workcraft.plugins.petri.Place;
import org.workcraft.plugins.petri.Transition;
import org.workcraft.plugins.petri.VisualPetri;
import org.workcraft.plugins.petri.VisualTransition;
import org.workcraft.utils.Hierarchy;
import org.workcraft.utils.WorkspaceUtils;
import org.workcraft.workspace.WorkspaceEntry;

import java.util.Set;
import java.util.stream.Collectors;

class FsmCommandTests {

    @BeforeAll
    static void init() {
        Framework framework = Framework.getInstance();
        framework.init();
        framework.resetConfig();
    }

    @Test
    void testFsmToPetriConversion() {
        Framework framework = Framework.getInstance();
        VisualFsm fsm = FsmTestUtils.createCycle();
        VisualState s0 = fsm.getVisualComponentByMathReference("s0", VisualState.class);
        FsmTestUtils.connect(fsm, s0, s0, null);

        WorkspaceEntry fsmWe = FsmTestUtils.createWork(fsm, "cycle");
        FsmToPetriConversionCommand command = new FsmToPetriConversionCommand();
        Assertions.assertEquals("Petri Net", command.getDisplayName());
        Assertions.assertTrue(command.isApplicableTo(fsmWe));

        WorkspaceEntry petriWe = command.execute(fsmWe);
        VisualPetri petri = WorkspaceUtils.getAs(petriWe, VisualPetri.class);
        Petri math = petri.getMathModel();
        Assertions.assertEquals(3, math.getPlaces().size());
        Assertions.assertEquals(4, math.getTransitions().size());
        Assertions.assertEquals(Set.of("s0", "s1", "s2"),
                math.getPlaces().stream().map(math::getNodeReference).collect(Collectors.toSet()));

        // Only the initial state is marked
        Assertions.assertEquals(1, math.getPlaces().stream().mapToInt(Place::getTokens).sum());
        Assertions.assertEquals(1, ((Place) math.getNodeByReference("s0")).getTokens());

        // Every event becomes a transition with one place in preset and one in postset
        for (Transition transition : math.getTransitions()) {
            Assertions.assertEquals(1, math.getPreset(transition).size());
            Assertions.assertEquals(1, math.getPostset(transition).size());
        }

        Set<String> labels = petri.getVisualTransitions().stream()
                .map(VisualTransition::getLabel).collect(Collectors.toSet());

        Assertions.assertEquals(Set.of("a", "b", "c", ""), labels);
        framework.closeWork(fsmWe);
        framework.closeWork(petriWe);
    }

    @Test
    void testFsmGraphConversions() {
        Framework framework = Framework.getInstance();
        WorkspaceEntry fsmWe = FsmTestUtils.createWork(FsmTestUtils.createCycle(), "cycle");

        FsmToGraphConversionCommand toGraph = new FsmToGraphConversionCommand();
        Assertions.assertEquals("Directed Graph", toGraph.getDisplayName());
        Assertions.assertTrue(toGraph.isApplicableTo(fsmWe));
        WorkspaceEntry graphWe = toGraph.execute(fsmWe);
        Graph graph = WorkspaceUtils.getAs(graphWe, Graph.class);
        Assertions.assertEquals(3, graph.getVertices().size());
        Assertions.assertEquals(3, Hierarchy.getDescendantsOfType(WorkspaceUtils.getAs(graphWe, VisualGraph.class).getRoot(),
                VisualConnection.class).size());

        GraphToFsmConversionCommand toFsm = new GraphToFsmConversionCommand();
        Assertions.assertEquals("Finite State Machine", toFsm.getDisplayName());
        Assertions.assertTrue(toFsm.isApplicableTo(graphWe));
        Assertions.assertFalse(toFsm.isApplicableTo(fsmWe));
        WorkspaceEntry newFsmWe = toFsm.execute(graphWe);
        Fsm fsm = WorkspaceUtils.getAs(newFsmWe, Fsm.class);
        Assertions.assertEquals(3, fsm.getStates().size());
        Assertions.assertEquals(3, fsm.getEvents().size());

        framework.closeWork(fsmWe);
        framework.closeWork(graphWe);
        framework.closeWork(newFsmWe);
    }

    @Test
    void testMergeStates() {
        Framework framework = Framework.getInstance();
        VisualFsm fsm = FsmTestUtils.createCycle();
        WorkspaceEntry we = FsmTestUtils.createWork(fsm, "cycle");
        MergeStateTransformationCommand command = new MergeStateTransformationCommand();
        Assertions.assertEquals("Merge selected states", command.getDisplayName());
        Assertions.assertTrue(command.isApplicableTo(we));

        fsm.selectNone();
        fsm.addToSelection(fsm.getVisualComponentByMathReference("s1", VisualState.class));
        fsm.addToSelection(fsm.getVisualComponentByMathReference("s2", VisualState.class));
        command.execute(we);

        Fsm math = fsm.getMathModel();
        Assertions.assertEquals(2, math.getStates().size());
        Assertions.assertEquals(3, math.getEvents().size());
        Assertions.assertEquals(Set.of("a", "b", "c"), math.getEvents().stream()
                .map(e -> math.getNodeReference(e.getSymbol())).collect(Collectors.toSet()));

        Assertions.assertSame(math.getEvents().stream().filter(e -> e.getFirst() == e.getSecond())
                .findFirst().orElseThrow().getSymbol(), math.getNodeByReference("b"));

        framework.closeWork(we);
    }

    @Test
    void testSplitStates() {
        Framework framework = Framework.getInstance();
        VisualFsm fsm = FsmTestUtils.createCycle();
        WorkspaceEntry we = FsmTestUtils.createWork(fsm, "cycle");
        SplitStateTransformationCommand command = new SplitStateTransformationCommand();
        Assertions.assertEquals("Split selected states", command.getDisplayName());
        Assertions.assertTrue(command.isApplicableTo(we));
        VisualState s1 = fsm.getVisualComponentByMathReference("s1", VisualState.class);
        Assertions.assertEquals("Split state", command.getPopupName(null, s1));

        fsm.selectNone();
        fsm.addToSelection(s1);
        command.execute(we);

        Fsm math = fsm.getMathModel();
        // The state with one incoming and one outgoing event is split into two states
        Assertions.assertEquals(4, math.getStates().size());
        Assertions.assertEquals(4, math.getEvents().size());
        Assertions.assertEquals(1, math.getStates().stream().filter(State::isInitial).count());

        // Known bug: events of the split state lose their symbols, only the untouched event keeps it
        Assertions.assertEquals(1, math.getSymbols().size());
        Assertions.assertEquals(1, math.getEvents().stream().filter(e -> e.getSymbol() != null).count());

        framework.closeWork(we);
    }

    @Test
    void testContractState() {
        Framework framework = Framework.getInstance();
        VisualFsm fsm = FsmTestUtils.createCycle();
        WorkspaceEntry we = FsmTestUtils.createWork(fsm, "cycle");
        ContractStateTransformationCommand command = new ContractStateTransformationCommand();
        Assertions.assertTrue(command.isApplicableTo(we));

        fsm.selectNone();
        fsm.addToSelection(fsm.getVisualComponentByMathReference("s1", VisualState.class));
        command.execute(we);

        Fsm math = fsm.getMathModel();
        // Known bug: the contracted state is not deleted, only a bypass event is added
        Assertions.assertEquals(3, math.getStates().size());
        Assertions.assertEquals(4, math.getEvents().size());
        Assertions.assertNotNull(math.getNodeByReference("s1"));

        framework.closeWork(we);
    }

    @Test
    void testVerificationOfCycle() {
        Framework framework = Framework.getInstance();
        WorkspaceEntry we = FsmTestUtils.createWork(FsmTestUtils.createCycle(), "cycle");

        Assertions.assertTrue(new DeterminismVerificationCommand().execute(we));
        Assertions.assertTrue(new DeadlockFreenessVerificationCommand().execute(we));
        Assertions.assertTrue(new ReachabilityVerificationCommand().execute(we));
        Assertions.assertTrue(new ReversibilityVerificationCommand().execute(we));

        new DeterminismVerificationCommand().run(we);
        new DeadlockFreenessVerificationCommand().run(we);
        new ReachabilityVerificationCommand().run(we);
        new ReversibilityVerificationCommand().run(we);

        Assertions.assertEquals("Determinism", new DeterminismVerificationCommand().getDisplayName());
        Assertions.assertEquals("Deadlock freeness", new DeadlockFreenessVerificationCommand().getDisplayName());
        Assertions.assertEquals("Unreachable state", new ReachabilityVerificationCommand().getDisplayName());
        Assertions.assertEquals("Reversibility", new ReversibilityVerificationCommand().getDisplayName());

        framework.closeWork(we);
    }

    @Test
    void testNondeterminism() {
        Framework framework = Framework.getInstance();
        VisualFsm duplicate = FsmTestUtils.createCycle();
        VisualState s0 = duplicate.getVisualComponentByMathReference("s0", VisualState.class);
        VisualState s2 = duplicate.getVisualComponentByMathReference("s2", VisualState.class);
        FsmTestUtils.connect(duplicate, s0, s2, "a");
        WorkspaceEntry duplicateWe = FsmTestUtils.createWork(duplicate, "duplicate");
        Assertions.assertFalse(new DeterminismVerificationCommand().execute(duplicateWe));

        VisualFsm epsilon = FsmTestUtils.createCycle();
        VisualState e0 = epsilon.getVisualComponentByMathReference("s0", VisualState.class);
        FsmTestUtils.connect(epsilon, e0, e0, null);
        WorkspaceEntry epsilonWe = FsmTestUtils.createWork(epsilon, "epsilon");
        Assertions.assertFalse(new DeterminismVerificationCommand().execute(epsilonWe));

        framework.closeWork(duplicateWe);
        framework.closeWork(epsilonWe);
    }

    @Test
    void testDeadlock() {
        Framework framework = Framework.getInstance();
        VisualFsm fsm = FsmTestUtils.createCycle();
        VisualState s2 = fsm.getVisualComponentByMathReference("s2", VisualState.class);
        VisualState sink = FsmTestUtils.createState(fsm, "sink", 8, 0);
        FsmTestUtils.connect(fsm, s2, sink, "d");
        WorkspaceEntry we = FsmTestUtils.createWork(fsm, "sink");
        Assertions.assertFalse(new DeadlockFreenessVerificationCommand().execute(we));

        // Known bug: a final deadlock state is reported as a deadlock in the message but not in the result
        sink.getReferencedComponent().setFinal(true);
        Assertions.assertTrue(new DeadlockFreenessVerificationCommand().execute(we));

        // A deadlock in a state not reachable from the initial state is not reported
        VisualFsm unreachable = FsmTestUtils.createCycle();
        FsmTestUtils.createState(unreachable, "sink", 8, 0);
        WorkspaceEntry unreachableWe = FsmTestUtils.createWork(unreachable, "unreachable");
        Assertions.assertTrue(new DeadlockFreenessVerificationCommand().execute(unreachableWe));

        framework.closeWork(we);
        framework.closeWork(unreachableWe);
    }

    @Test
    void testReachability() {
        Framework framework = Framework.getInstance();
        VisualFsm fsm = FsmTestUtils.createCycle();
        FsmTestUtils.createState(fsm, "isolated", 8, 0);
        WorkspaceEntry we = FsmTestUtils.createWork(fsm, "isolated");
        Assertions.assertFalse(new ReachabilityVerificationCommand().execute(we));
        framework.closeWork(we);
    }

    @Test
    void testReversibility() {
        Framework framework = Framework.getInstance();
        VisualFsm fsm = FsmTestUtils.createCycle();
        VisualState s1 = fsm.getVisualComponentByMathReference("s1", VisualState.class);
        VisualState sink = FsmTestUtils.createState(fsm, "sink", 8, 0);
        FsmTestUtils.connect(fsm, s1, sink, "d");
        WorkspaceEntry we = FsmTestUtils.createWork(fsm, "sink");
        Assertions.assertFalse(new ReversibilityVerificationCommand().execute(we));
        framework.closeWork(we);
    }

    @Test
    void testNotApplicable() {
        Framework framework = Framework.getInstance();
        WorkspaceEntry fsmWe = FsmTestUtils.createWork(FsmTestUtils.createCycle(), "cycle");
        WorkspaceEntry petriWe = new FsmToPetriConversionCommand().execute(fsmWe);

        Assertions.assertNull(new DeterminismVerificationCommand().execute(petriWe));
        Assertions.assertNull(new DeadlockFreenessVerificationCommand().execute(petriWe));
        Assertions.assertNull(new ReachabilityVerificationCommand().execute(petriWe));
        Assertions.assertNull(new ReversibilityVerificationCommand().execute(petriWe));
        Assertions.assertFalse(new FsmToPetriConversionCommand().isApplicableTo(petriWe));
        Assertions.assertFalse(new MergeStateTransformationCommand().isApplicableTo(petriWe));

        framework.closeWork(fsmWe);
        framework.closeWork(petriWe);
    }

}
