package org.workcraft.plugins.circuit.commands;

import org.workcraft.commands.AbstractTransformationCommand;
import org.workcraft.commands.NodeTransformer;
import org.workcraft.dom.visual.ConnectionHelper;
import org.workcraft.dom.visual.VisualModel;
import org.workcraft.dom.visual.VisualNode;
import org.workcraft.dom.visual.connections.VisualConnection;
import org.workcraft.exceptions.InvalidConnectionException;
import org.workcraft.plugins.circuit.VisualCircuit;
import org.workcraft.plugins.circuit.VisualCircuitConnection;
import org.workcraft.plugins.circuit.VisualJoint;
import org.workcraft.utils.Hierarchy;
import org.workcraft.utils.LogUtils;
import org.workcraft.utils.WorkspaceUtils;
import org.workcraft.workspace.ModelEntry;
import org.workcraft.workspace.WorkspaceEntry;

import java.awt.geom.Point2D;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.LinkedList;
import java.util.Set;

public class DissolveJointTransformationCommand extends AbstractTransformationCommand implements NodeTransformer {

    @Override
    public String getDisplayName() {
        return "Dissolve joints (selected or all)";
    }

    @Override
    public String getPopupName(ModelEntry me, VisualNode node) {
        return "Dissolve joint";
    }

    @Override
    public boolean isApplicableTo(WorkspaceEntry we) {
        return WorkspaceUtils.isApplicable(we, VisualCircuit.class);
    }

    @Override
    public boolean isApplicableTo(VisualNode node) {
        return node instanceof VisualJoint;
    }

    @Override
    public boolean isEnabled(ModelEntry me, VisualNode node) {
        boolean result = false;
        if (node instanceof VisualJoint) {
            VisualModel visualModel = me.getVisualModel();
            if (visualModel != null) {
                result = (visualModel.getPreset(node).size() == 1) && (visualModel.getPostset(node).size() > 1);
            }
        }
        return result;
    }

    @Override
    public Position getPosition() {
        return Position.BOTTOM_MIDDLE;
    }

    @Override
    public Collection<VisualNode> collectNodes(VisualModel model) {
        Collection<VisualNode> joints = new LinkedHashSet<>();
        if (model instanceof VisualCircuit circuit) {
            joints.addAll(Hierarchy.getDescendantsOfType(circuit.getRoot(), VisualJoint.class));
            Collection<VisualNode> selection = circuit.getSelection();
            if (!selection.isEmpty()) {
                HashSet<VisualNode> selectedJoints = new HashSet<>(selection);
                selectedJoints.retainAll(joints);
                if (!selectedJoints.isEmpty()) {
                    joints.retainAll(selection);
                }
            }
        }
        return joints;
    }

    @Override
    public void transformNode(VisualModel model, VisualNode node) {
        if ((model instanceof VisualCircuit circuit) && (node instanceof VisualJoint joint)) {
            Set<VisualConnection> connections = new LinkedHashSet<>(model.getConnections(node));
            VisualCircuitConnection predConnection = null;
            for (VisualConnection connection: connections) {
                if (!(connection instanceof VisualCircuitConnection)) continue;
                if (connection.getSecond() == node) {
                    predConnection = (VisualCircuitConnection) connection;
                }
            }
            if (predConnection != null) {
                for (VisualConnection connection: connections) {
                    if (!(connection instanceof VisualCircuitConnection succConnection)) continue;
                    if (connection.getFirst() == node) {
                        LinkedList<Point2D> locations = ConnectionHelper.getMergedControlPoints(
                                joint, predConnection, succConnection);

                        circuit.remove(succConnection);
                        try {
                            VisualCircuitConnection newConnection = (VisualCircuitConnection) circuit.connect(
                                    predConnection.getFirst(), succConnection.getSecond());

                            newConnection.mixStyle(predConnection, succConnection);
                            ConnectionHelper.addControlPoints(newConnection, locations);
                        } catch (InvalidConnectionException e) {
                            LogUtils.logWarning(e.getMessage());
                        }
                    }
                }
            }
            circuit.remove(joint);
        }
    }

}
