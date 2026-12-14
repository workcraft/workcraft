package org.workcraft.plugins.fsm;

import org.workcraft.Framework;
import org.workcraft.exceptions.InvalidConnectionException;
import org.workcraft.workspace.ModelEntry;
import org.workcraft.workspace.WorkspaceEntry;

final class FsmTestUtils {

    private FsmTestUtils() {
    }

    static VisualState createState(VisualFsm fsm, String name, double x, double y) {
        VisualState state = fsm.createVisualComponent(fsm.getMathModel().createState(name), VisualState.class);
        state.setPosition(new java.awt.geom.Point2D.Double(x, y));
        return state;
    }

    static VisualEvent connect(VisualFsm fsm, VisualState first, VisualState second, String symbolName) {
        try {
            VisualEvent event = (VisualEvent) fsm.connect(first, second);
            if (symbolName != null) {
                event.getReferencedConnection().setSymbol(fsm.getMathModel().getOrCreateSymbol(symbolName));
            }
            return event;
        } catch (InvalidConnectionException e) {
            throw new RuntimeException(e);
        }
    }

    // Cycle s0 -a-> s1 -b-> s2 -c-> s0 with s0 initial
    static VisualFsm createCycle() {
        VisualFsm fsm = new VisualFsm(new Fsm());
        VisualState s0 = createState(fsm, "s0", 0, 0);
        VisualState s1 = createState(fsm, "s1", 4, 0);
        VisualState s2 = createState(fsm, "s2", 4, 4);
        connect(fsm, s0, s1, "a");
        connect(fsm, s1, s2, "b");
        connect(fsm, s2, s0, "c");
        return fsm;
    }

    static WorkspaceEntry createWork(VisualFsm fsm, String name) {
        return Framework.getInstance().createWork(new ModelEntry(new FsmDescriptor(), fsm), name);
    }

}
