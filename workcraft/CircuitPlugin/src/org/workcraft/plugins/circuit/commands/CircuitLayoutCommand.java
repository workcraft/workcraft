package org.workcraft.plugins.circuit.commands;

import org.workcraft.Framework;
import org.workcraft.commands.AbstractLayoutCommand;
import org.workcraft.dom.Container;
import org.workcraft.dom.Node;
import org.workcraft.dom.visual.*;
import org.workcraft.dom.visual.connections.ConnectionGraphic;
import org.workcraft.dom.visual.connections.Polyline;
import org.workcraft.dom.visual.connections.VisualConnection;
import org.workcraft.exceptions.InvalidConnectionException;
import org.workcraft.exceptions.LayoutException;
import org.workcraft.plugins.builtin.commands.StraightenConnectionTransformationCommand;
import org.workcraft.plugins.circuit.*;
import org.workcraft.plugins.circuit.placement.ComponentPlacer;
import org.workcraft.plugins.circuit.routing.RouterClient;
import org.workcraft.plugins.circuit.routing.basic.Point;
import org.workcraft.plugins.circuit.routing.impl.Route;
import org.workcraft.plugins.circuit.routing.impl.Router;
import org.workcraft.plugins.circuit.routing.impl.RouterTask;
import org.workcraft.tasks.ProgressMonitor;
import org.workcraft.tasks.Result;
import org.workcraft.tasks.SubtaskMonitor;
import org.workcraft.tasks.Task;
import org.workcraft.utils.Hierarchy;
import org.workcraft.utils.ModelUtils;
import org.workcraft.utils.WorkspaceUtils;
import org.workcraft.workspace.WorkspaceEntry;

import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.*;

public class CircuitLayoutCommand extends AbstractLayoutCommand {

    private static final double START_TO_JOINT_DISTANCE_THRESHOLD = 0.1;
    private static final double SAME_POINT_DISTANCE_THRESHOLD = 0.1;
    private static final double SAME_POINT_GRADIENT_THRESHOLD = 0.01;

    @Override
    public String getDisplayName() {
        return "Circuit placement and routing";
    }

    @Override
    public boolean isApplicableTo(WorkspaceEntry we) {
        return WorkspaceUtils.isApplicable(we, VisualCircuit.class);
    }

    @Override
    public boolean layout(VisualModel model, ProgressMonitor<?> monitor) {
        if (model instanceof VisualCircuit circuit) {
            // Replicas are as wide as their names, which have no size until drawn
            circuit.getVisualReplicaContacts().forEach(replica -> ModelUtils.refreshBoundingBox(circuit, replica));
            // Comments next to wires are recognised before the wires are straightened
            ComponentPlacer placer = new ComponentPlacer(circuit);
            prepareConnections(circuit);
            if (!skipLayoutPlacement()) {
                setContactOrientation(circuit);
                placer.place();
                alignReplicas(circuit);
            }
            if (skipLayoutRouting()) {
                routeSelfLoops(circuit);
            } else if (!routeWires(circuit, monitor)) {
                return false;
            }
            mergeConnections(circuit);
        }
        return true;
    }

    public boolean skipLayoutPlacement() {
        return false;
    }

    public boolean skipLayoutRouting() {
        return false;
    }

    private void setContactOrientation(VisualCircuit circuit) {
        for (VisualContact port: circuit.getVisualPorts()) {
            port.setDefaultDirection();
        }

        for (VisualFunctionComponent component: circuit.getVisualFunctionComponents()) {
            for (VisualContact contact : component.getVisualContacts()) {
                if (contact.isInput()) {
                    contact.setPosition(new Point2D.Double(-1.5, 0.0));
                } else {
                    contact.setPosition(new Point2D.Double(1.5, 0.0));
                }
            }
            component.setContactsDefaultPosition();
            component.repackContactsPosition();
        }
    }

    private void prepareConnections(VisualCircuit circuit) {
        circuit.selectNone();
        // Dissolve joints
        DissolveJointTransformationCommand dissolveJointsCommand = new DissolveJointTransformationCommand();
        Collection<VisualNode> joints = dissolveJointsCommand.collectNodes(circuit);
        dissolveJointsCommand.transformNodes(circuit, joints);
        // Straighten connections
        StraightenConnectionTransformationCommand straightenConnectionsCommand = new StraightenConnectionTransformationCommand();
        Collection<VisualNode> connections = straightenConnectionsCommand.collectNodes(circuit);
        straightenConnectionsCommand.transformNodes(circuit, connections);
    }

    private void routeSelfLoops(VisualCircuit circuit) {
        for (VisualConnection connection: Hierarchy.getDescendantsOfType(circuit.getRoot(), VisualConnection.class)) {
            VisualNode firstNode = connection.getFirst();
            VisualNode secondNode = connection.getSecond();
            if ((firstNode instanceof VisualContact firstContact) && (secondNode instanceof VisualContact secondContact)) {
                if (!firstContact.isPort() && !secondContact.isPort()
                            && (firstContact.getParent() == secondContact.getParent())) {
                    Point2D firstPos = firstContact.getRootSpacePosition();
                    Point2D secondPos = secondContact.getRootSpacePosition();
                    Node parent = firstContact.getParent();
                    double h = 2.0;
                    if (parent instanceof VisualCircuitComponent component) {
                        Rectangle2D bb = component.getInternalBoundingBoxInLocalSpace();
                        h = bb.getHeight();
                    }
                    double d = firstPos.getY() - secondPos.getY();
                    double dx = 1.0 - Math.abs(d);
                    if (dx < 0.0) dx = 0.0;
                    double dy = (d > 0) ? h - d : -h - d;
                    ConnectionGraphic graphic = connection.getGraphic();
                    if (graphic instanceof Polyline polyline) {
                        polyline.addControlPoint(new Point2D.Double(firstPos.getX(), firstPos.getY() - dy));
                        polyline.addControlPoint(new Point2D.Double(secondPos.getX() - dx, firstPos.getY() - dy));
                        polyline.addControlPoint(new Point2D.Double(secondPos.getX() - dx, secondPos.getY()));
                    }
                }
            }
        }
    }

    private void alignReplicas(VisualCircuit circuit) {
        for (VisualReplicaContact replicaContact : circuit.getVisualReplicaContacts()) {
            double x = 0.0;
            double y = 0.0;
            int count = 0;
            for (VisualNode drivenNode : circuit.getPostset(replicaContact)) {
                if (drivenNode instanceof VisualTransformableNode drivenTransformableNode) {
                    double drivenX = drivenTransformableNode.getRootSpaceX();
                    x = count > 0 ? Math.min(x, drivenX) : drivenX;
                    y += drivenTransformableNode.getRootSpaceY();
                    count++;
                }
            }
            if (count > 0) {
                double xOffset =  0.5 + 0.5 * replicaContact.getBoundingBoxInLocalSpace().getWidth();
                replicaContact.setRootSpacePosition(new Point2D.Double(x - xOffset, y / count));
            }
        }
    }

    private boolean routeWires(VisualCircuit circuit, ProgressMonitor<?> parentMonitor) {
        Router router = new Router();
        RouterClient routingClient = new RouterClient();
        RouterTask routerTask = routingClient.registerObstacles(circuit);
        // Only the slow search for routes is a task: it does not access the circuit, which may be on display
        Task<Void> task = monitor -> router.routeConnections(routerTask, monitor::isCancelRequested)
                ? Result.success() : Result.cancel();

        Result<?> result = Framework.getInstance().getTaskManager().execute(task,
                "Routing circuit wires...", new SubtaskMonitor<>(parentMonitor));

        if (result.isCancel()) {
            return false;
        }
        if (result.isFailure()) {
            throw new LayoutException("Failed to route circuit wires:\n" + result.getCause());
        }
        for (Route route: router.getRoutingResult()) {
            VisualContact srcContact = routingClient.getContact(route.source);
            VisualContact dstContact = routingClient.getContact(route.destination);
            VisualConnection connection = circuit.getConnection(srcContact, dstContact);
            if (connection != null) {
                List<Point2D> locationsInRootSpace = new ArrayList<>();
                for (Point routePoint: route.getPoints()) {
                    locationsInRootSpace.add(new Point2D.Double(routePoint.getX(), routePoint.getY()));
                }
                ConnectionHelper.addControlPoints(connection, locationsInRootSpace);
            }
        }
        return true;
    }

    private void mergeConnections(VisualCircuit circuit) {
        boolean progress = true;
        while (progress) {
            progress = false;
            Collection<VisualConnection> connections = Hierarchy.getDescendantsOfType(circuit.getRoot(), VisualConnection.class);
            for (VisualConnection c1: connections) {
                for (VisualConnection c2: connections) {
                    if (mergeConnections(circuit, c1, c2)) {
                        progress = true;
                        break;
                    }
                }
                if (progress) break;
            }
        }
    }

    private boolean mergeConnections(VisualCircuit circuit, VisualConnection c1, VisualConnection c2) {
        if ((c1 != c2) && (c1.getFirst() == c2.getFirst())) {
            VisualTransformableNode src = (VisualTransformableNode) c1.getFirst();
            Point2D startPos = src.getRootSpacePosition();
            Point2D commonPos = getLastCommonPointInRootSpace(c1, c2);
            if ((commonPos != null) && (startPos.distance(commonPos) > START_TO_JOINT_DISTANCE_THRESHOLD)) {
                VisualJoint j1 = getCommonJoint(c1, commonPos);
                VisualJoint j2 = getCommonJoint(c2, commonPos);
                if ((j1 == null) && (j2 == null)) {
                    mergeCommonConnectionSegment(circuit, c1, c2, commonPos);
                }
                if ((j1 != null) && (j2 == null)) {
                    appendConnection(circuit, j1, c2);
                }
                if ((j1 == null) && (j2 != null)) {
                    appendConnection(circuit, j2, c1);
                }
                if ((j1 != null) && (j2 != null)) {
                    mergeJoints(circuit, j1, j2);
                }
                return true;
            }
        }
        return false;
    }

    private VisualJoint getCommonJoint(VisualConnection connection, Point2D commonPos) {
        if (connection.getSecond() instanceof VisualJoint joint) {
            if (commonPos.distance(joint.getRootSpacePosition()) < SAME_POINT_DISTANCE_THRESHOLD) {
                return joint;
            }
        }
        return null;
    }

    private Point2D getLastCommonPointInRootSpace(VisualConnection c1, VisualConnection c2) {
        if (c1.getFirst() != c2.getFirst()) {
            return null;
        }
        Point2D pos = ((VisualTransformableNode) c1.getFirst()).getRootSpacePosition();
        ConnectionGraphic g1 = c1.getGraphic();
        ConnectionGraphic g2 = c2.getGraphic();
        if ((g1 instanceof Polyline poly1) && (g2 instanceof Polyline poly2)) {
            int count = Math.min(poly1.getControlPointCount(), poly2.getControlPointCount());
            for (int i = 0; i <= count; i++) {
                Point2D pos1 = (i < poly1.getControlPointCount()) ? poly1.getControlPoint(i).getRootSpacePosition()
                                       : ((VisualTransformableNode) c1.getSecond()).getRootSpacePosition();
                Point2D pos2 = (i < poly2.getControlPointCount()) ? poly2.getControlPoint(i).getRootSpacePosition()
                                       : ((VisualTransformableNode) c2.getSecond()).getRootSpacePosition();
                if (pos1.distance(pos2) < SAME_POINT_DISTANCE_THRESHOLD) {
                    pos = pos1;
                } else {
                    double gradient = ConnectionHelper.calcGradient(pos, pos1, pos2);
                    boolean sameSide = ((pos2.getX() > pos.getX()) == (pos1.getX() > pos.getX()))
                                               && ((pos2.getY() > pos.getY()) == (pos1.getY() > pos.getY()));
                    if ((Math.abs(gradient) < SAME_POINT_GRADIENT_THRESHOLD) && sameSide) {
                        pos = (pos.distanceSq(pos1) < pos.distanceSq(pos2)) ? pos1 : pos2;
                    }
                    break;
                }
            }
        }
        return pos;
    }

    private void appendConnection(VisualCircuit circuit, VisualJoint joint, VisualConnection connection) {
        Point2D pInRootSpace = joint.getRootSpacePosition();
        LinkedList<Point2D> suffixLocationsInRootSpace = getSuffixLocationsInRootSpace(connection, pInRootSpace);
        circuit.remove(connection);
        try {
            VisualConnection succConnection = circuit.connect(joint, connection.getSecond());
            ConnectionHelper.addControlPoints(succConnection, suffixLocationsInRootSpace);
            succConnection.copyStyle(connection);
        } catch (InvalidConnectionException ignored) {
        }
    }

    private void mergeCommonConnectionSegment(VisualCircuit circuit, VisualConnection c1, VisualConnection c2, Point2D pInRootSpace) {
        AffineTransform rootToLocalTransform = TransformHelper.getTransformFromRoot(c1);
        Point2D pInLocalSpace = rootToLocalTransform.transform(pInRootSpace, null);
        LinkedList<Point2D> commonLocationsInRootSpace = ConnectionHelper.getPrefixControlPoints(c1, pInLocalSpace);
        LinkedList<Point2D> c1LocationsInRootSpace = getSuffixLocationsInRootSpace(c1, pInRootSpace);
        LinkedList<Point2D> c2LocationsInRootSpace = getSuffixLocationsInRootSpace(c2, pInRootSpace);

        Container container = Hierarchy.getNearestContainer(c1, c2);
        VisualJoint joint = circuit.createJoint(container);
        joint.setRootSpacePosition(pInRootSpace);
        circuit.remove(c1);
        circuit.remove(c2);

        try {
            VisualConnection commonConnection = circuit.connect(c1.getFirst(), joint);
            commonConnection.mixStyle(c1, c2);
            ConnectionHelper.addControlPoints(commonConnection, commonLocationsInRootSpace);

            VisualConnection succ1Connection = circuit.connect(joint, c1.getSecond());
            ConnectionHelper.addControlPoints(succ1Connection, c1LocationsInRootSpace);
            succ1Connection.copyStyle(c1);

            VisualConnection succ2Connection = circuit.connect(joint, c2.getSecond());
            ConnectionHelper.addControlPoints(succ2Connection, c2LocationsInRootSpace);
            succ2Connection.copyStyle(c2);
        } catch (InvalidConnectionException ignored) {
        }
    }

    private LinkedList<Point2D> getSuffixLocationsInRootSpace(VisualConnection connection, Point2D pInRootSpace) {
        AffineTransform rootToLocalTransform = TransformHelper.getTransformFromRoot(connection);
        Point2D pInLocalSpace = rootToLocalTransform.transform(pInRootSpace, null);
        return ConnectionHelper.getSuffixControlPoints(connection, pInLocalSpace);
    }

    private void mergeJoints(VisualCircuit circuit, VisualJoint j1, VisualJoint j2) {
        Map<VisualConnection, List<Point2D>> connectionToLocations = new LinkedHashMap<>();
        for (VisualConnection connection : circuit.getConnections(j1)) {
            if ((connection != null) && (connection.getFirst() == j1)) {
                connectionToLocations.put(connection, ConnectionHelper.getControlPoints(connection));
            }
        }
        circuit.remove(j1);
        for (VisualConnection connection: connectionToLocations.keySet()) {
            try {
                VisualConnection newConnection = circuit.connect(j2, connection.getSecond());
                ConnectionHelper.addControlPoints(newConnection, connectionToLocations.get(connection));
                newConnection.copyStyle(connection);
            } catch (InvalidConnectionException ignored) {
            }
        }
    }

}
