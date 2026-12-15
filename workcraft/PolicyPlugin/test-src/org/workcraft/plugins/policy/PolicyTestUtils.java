package org.workcraft.plugins.policy;

import org.workcraft.Framework;
import org.workcraft.dom.visual.VisualModel;
import org.workcraft.dom.visual.VisualNode;
import org.workcraft.exceptions.InvalidConnectionException;
import org.workcraft.plugins.petri.VisualPlace;
import org.workcraft.workspace.ModelEntry;
import org.workcraft.workspace.WorkspaceEntry;

import java.awt.geom.Point2D;

final class PolicyTestUtils {

    private PolicyTestUtils() {
    }

    static VisualPlace createPlace(VisualPolicy policy, String name, int tokens, double x, double y) {
        VisualPlace place = policy.createPlace(name, null);
        place.getReferencedComponent().setTokens(tokens);
        place.setPosition(new Point2D.Double(x, y));
        return place;
    }

    static VisualBundledTransition createTransition(VisualPolicy policy, String name, double x, double y) {
        BundledTransition transition = policy.getMathModel().createNode(name, null, BundledTransition.class);
        VisualBundledTransition result = policy.createVisualComponent(transition, VisualBundledTransition.class);
        result.setPosition(new Point2D.Double(x, y));
        return result;
    }

    static void connect(VisualModel policy, VisualNode first,
            VisualNode second) {

        try {
            policy.connect(first, second);
        } catch (InvalidConnectionException e) {
            throw new RuntimeException(e);
        }
    }

    // Two independent flows p0 -> t0 -> p1 and p2 -> t1 -> p3, both initially marked
    static VisualPolicy createParallelFlows() {
        VisualPolicy policy = new VisualPolicy(new Policy());
        VisualPlace p0 = createPlace(policy, "p0", 1, 0, 0);
        VisualPlace p1 = createPlace(policy, "p1", 0, 4, 0);
        VisualPlace p2 = createPlace(policy, "p2", 1, 0, 4);
        VisualPlace p3 = createPlace(policy, "p3", 0, 4, 4);
        VisualBundledTransition t0 = createTransition(policy, "t0", 2, 0);
        VisualBundledTransition t1 = createTransition(policy, "t1", 2, 4);
        connect(policy, p0, t0);
        connect(policy, t0, p1);
        connect(policy, p2, t1);
        connect(policy, t1, p3);
        return policy;
    }

    // Cycle p0 -> t0 -> p1 -> t1 -> p0, marked in p0, which never deadlocks
    static VisualPolicy createCycle() {
        VisualPolicy policy = new VisualPolicy(new Policy());
        VisualPlace p0 = createPlace(policy, "p0", 1, 0, 0);
        VisualPlace p1 = createPlace(policy, "p1", 0, 4, 0);
        VisualBundledTransition t0 = createTransition(policy, "t0", 2, -1);
        VisualBundledTransition t1 = createTransition(policy, "t1", 2, 1);
        connect(policy, p0, t0);
        connect(policy, t0, p1);
        connect(policy, p1, t1);
        connect(policy, t1, p0);
        return policy;
    }

    static WorkspaceEntry createWork(VisualPolicy policy, String name) {
        return Framework.getInstance().createWork(new ModelEntry(new PolicyDescriptor(), policy), name);
    }

}
