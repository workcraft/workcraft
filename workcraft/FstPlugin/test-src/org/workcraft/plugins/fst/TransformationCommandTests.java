package org.workcraft.plugins.fst;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.workcraft.Framework;
import org.workcraft.exceptions.InvalidConnectionException;
import org.workcraft.plugins.fsm.VisualState;
import org.workcraft.plugins.fsm.commands.MergeStateTransformationCommand;
import org.workcraft.plugins.fsm.commands.SplitStateTransformationCommand;
import org.workcraft.workspace.ModelEntry;
import org.workcraft.workspace.WorkspaceEntry;

import java.awt.geom.Point2D;
import java.util.Map;
import java.util.stream.Collectors;

class TransformationCommandTests {

    @BeforeAll
    static void init() {
        Framework framework = Framework.getInstance();
        framework.init();
        framework.resetConfig();
    }

    @Test
    void testSplitState() {
        Framework framework = Framework.getInstance();
        VisualFst fst = createCycle();
        WorkspaceEntry we = framework.createWork(new ModelEntry(new FstDescriptor(), fst), "cycle");
        fst.selectNone();
        fst.addToSelection(fst.getVisualComponentByMathReference("s1", VisualState.class));
        new SplitStateTransformationCommand().execute(we);

        // Events of the split state keep their signals and directions
        Assertions.assertEquals(Map.of("a", SignalEvent.Direction.PLUS, "b", SignalEvent.Direction.PLUS,
                "c", SignalEvent.Direction.MINUS), getSignalDirections(fst.getMathModel()));

        framework.closeWork(we);
    }

    @Test
    void testMergeStates() {
        Framework framework = Framework.getInstance();
        VisualFst fst = createCycle();
        WorkspaceEntry we = framework.createWork(new ModelEntry(new FstDescriptor(), fst), "cycle");
        fst.selectNone();
        fst.addToSelection(fst.getVisualComponentByMathReference("s1", VisualState.class));
        fst.addToSelection(fst.getVisualComponentByMathReference("s2", VisualState.class));
        new MergeStateTransformationCommand().execute(we);

        // Events of the merged states keep their signals and directions
        Assertions.assertEquals(Map.of("a", SignalEvent.Direction.PLUS, "b", SignalEvent.Direction.PLUS,
                "c", SignalEvent.Direction.MINUS), getSignalDirections(fst.getMathModel()));

        framework.closeWork(we);
    }

    // Cycle s0 -a+-> s1 -b+-> s2 -c--> s0
    private static VisualFst createCycle() {
        VisualFst fst = new VisualFst(new Fst());
        VisualState s0 = createState(fst, "s0", 0, 0);
        VisualState s1 = createState(fst, "s1", 4, 0);
        VisualState s2 = createState(fst, "s2", 4, 4);
        connect(fst, s0, s1, "a", SignalEvent.Direction.PLUS);
        connect(fst, s1, s2, "b", SignalEvent.Direction.PLUS);
        connect(fst, s2, s0, "c", SignalEvent.Direction.MINUS);
        return fst;
    }

    private static VisualState createState(VisualFst fst, String name, double x, double y) {
        VisualState state = fst.createVisualComponent(fst.getMathModel().createState(name), VisualState.class);
        state.setPosition(new Point2D.Double(x, y));
        return state;
    }

    private static void connect(VisualFst fst, VisualState first, VisualState second, String signalName,
            SignalEvent.Direction direction) {

        Fst math = fst.getMathModel();
        Signal signal = math.getOrCreateSignal(signalName, Signal.Type.OUTPUT);
        SignalEvent event = math.createSignalEvent(first.getReferencedComponent(), second.getReferencedComponent(), signal);
        event.setDirection(direction);
        try {
            fst.connect(first, second, event);
        } catch (InvalidConnectionException e) {
            throw new RuntimeException(e);
        }
    }

    private static Map<String, SignalEvent.Direction> getSignalDirections(Fst fst) {
        return fst.getSignalEvents().stream()
                .filter(event -> event.getSymbol().getType() != Signal.Type.DUMMY)
                .collect(Collectors.toMap(event -> fst.getNodeReference(event.getSymbol()), SignalEvent::getDirection));
    }

}
