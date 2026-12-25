package org.workcraft.plugins.circuit.routing;

import org.workcraft.dom.visual.BoundingBoxHelper;
import org.workcraft.dom.visual.VisualComment;
import org.workcraft.dom.visual.VisualComponent;
import org.workcraft.dom.visual.VisualNode;
import org.workcraft.dom.visual.VisualTransformableNode;
import org.workcraft.plugins.circuit.utils.CircuitUtils;
import org.workcraft.plugins.circuit.VisualCircuit;
import org.workcraft.plugins.circuit.VisualContact;
import org.workcraft.plugins.circuit.VisualFunctionComponent;
import org.workcraft.plugins.circuit.VisualReplicaContact;
import org.workcraft.plugins.circuit.routing.basic.*;
import org.workcraft.plugins.circuit.routing.impl.RouterTask;
import org.workcraft.types.TwoWayMap;
import org.workcraft.utils.Hierarchy;

import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.Collection;
import java.util.Map.Entry;

/**
 * The class creates the routing task and keeps association of VisualContacts with RouterPorts.
 */
public class RouterClient {

    /** How far from a pin a comment can be the name of its wire. */
    private static final double MAX_WIRE_NAME_DISTANCE = 3.0;

    private final TwoWayMap<VisualContact, RouterPort> contactToRouterPortMap = new TwoWayMap<>();

    public RouterTask registerObstacles(VisualCircuit circuit) {
        contactToRouterPortMap.clear();
        RouterTask routerTask = new RouterTask();
        for (VisualFunctionComponent component: circuit.getVisualFunctionComponents()) {
            Rectangle2D bb = getBoundingBoxInRootSpace(component);
            Rectangle internalBoundingBox = new Rectangle(bb.getX(), bb.getY(), bb.getWidth(), bb.getHeight());
            routerTask.addRectangle(internalBoundingBox);
            for (VisualContact contact: component.getVisualContacts()) {
                Point pos = new Point(contact.getRootSpaceX(), contact.getRootSpaceY());
                RouterPort routerPort = new RouterPort(getDirection(contact), pos);
                contactToRouterPortMap.put(contact, routerPort);
                routerTask.addPort(routerPort);
                Line portSegment = internalBoundingBox.getPortSegment(pos);
                routerTask.addSegment(portSegment);
            }
        }

        for (VisualContact port: circuit.getVisualPorts()) {
            Rectangle2D bb = getBoundingBoxInRootSpace(port);
            routerTask.addRectangle(new Rectangle(bb.getX(), bb.getY(), bb.getWidth(), bb.getHeight()));
            Point pos = new Point(bb.getCenterX(), bb.getCenterY());
            RouterPort routerPort = new RouterPort(getDirection(port), pos);
            contactToRouterPortMap.put(port, routerPort);
            routerTask.addPort(routerPort);
        }

        for (VisualReplicaContact replica : circuit.getVisualReplicaContacts()) {
            Rectangle2D bb = getBoundingBoxInRootSpace(replica, replica.getBoundingBoxInLocalSpace());
            Rectangle rectangle = new Rectangle(bb.getX(), bb.getY(), bb.getWidth(), bb.getHeight());
            routerTask.addRectangle(rectangle);
            for (VisualNode node : circuit.getPostset(replica)) {
                if (node instanceof VisualContact contact) {
                    routerTask.addSegment(rectangle.getPortSegment(
                            new Point(contact.getRootSpaceX(), contact.getRootSpaceY())));
                }
            }
        }

        for (VisualComment comment : Hierarchy.getDescendantsOfType(circuit.getRoot(), VisualComment.class)) {
            Rectangle2D bb = getBoundingBoxInRootSpace(comment, comment.getBoundingBoxInLocalSpace());
            if (!isWireName(comment, bb, routerTask.getPorts())) {
                routerTask.addRectangle(new Rectangle(bb.getX(), bb.getY(), bb.getWidth(), bb.getHeight()));
            }
        }

        for (Entry<VisualContact, RouterPort> entry: contactToRouterPortMap.entrySet()) {
            VisualContact srcContact = entry.getKey();
            if (srcContact.isDriven()) continue;
            RouterPort srcRouterPort = entry.getValue();
            for (VisualContact dstContact : CircuitUtils.findWiredContacts(circuit, srcContact)) {
                RouterPort dstRouterPort = getRouterPort(dstContact);
                routerTask.addConnection(new RouterConnection(srcRouterPort, dstRouterPort));
            }
        }
        return routerTask;
    }

    /**
     * Returns true for a comment of one line in front of a pin, as the wire of the pin should not go round its name.
     */
    private boolean isWireName(VisualComment comment, Rectangle2D bb, Collection<RouterPort> pins) {
        // Include the space that wires leave above and below obstacles
        Rectangle2D area = BoundingBoxHelper.expand(bb, 0.0, 1.0);
        return !comment.getLabel().contains("|") && pins.stream().anyMatch(pin -> {
            double x = pin.getLocation().getX();
            double y = pin.getLocation().getY();
            return area.intersectsLine(x, y, x + MAX_WIRE_NAME_DISTANCE * pin.getDirection().getDx(),
                    y + MAX_WIRE_NAME_DISTANCE * pin.getDirection().getDy());
        });
    }

    private Rectangle2D getBoundingBoxInRootSpace(VisualComponent component) {
        return getBoundingBoxInRootSpace(component, component.getInternalBoundingBoxInLocalSpace());
    }

    private Rectangle2D getBoundingBoxInRootSpace(VisualTransformableNode node, Rectangle2D bb) {
        Point2D p = node.getRootSpaceTranslation();
        return new Rectangle2D.Double(bb.getX() + p.getX(), bb.getY() + p.getY(), bb.getWidth(), bb.getHeight());
    }

    private PortDirection getDirection(VisualContact contact) {
        VisualContact.Direction direction = contact.getDirection();
        PortDirection converted = null;
        switch (direction) {
            case EAST -> converted = PortDirection.EAST;
            case WEST -> converted = PortDirection.WEST;
            case NORTH -> converted = PortDirection.NORTH;
            case SOUTH -> converted = PortDirection.SOUTH;
        }

        if (contact.isPort()) {
            converted = converted.flip();
        }
        return converted;
    }

    public VisualContact getContact(RouterPort routerPort) {
        return contactToRouterPortMap.getKey(routerPort);
    }

    public RouterPort getRouterPort(VisualContact contact) {
        return contactToRouterPortMap.getValue(contact);
    }

}
