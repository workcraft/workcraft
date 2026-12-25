package org.workcraft.plugins.circuit.placement;

import org.workcraft.dom.visual.BoundingBoxHelper;
import org.workcraft.dom.visual.ConnectionHelper;
import org.workcraft.dom.visual.TransformHelper;
import org.workcraft.dom.visual.VisualComment;
import org.workcraft.dom.visual.VisualComponent;
import org.workcraft.dom.visual.connections.VisualConnection;
import org.workcraft.plugins.circuit.Contact;
import org.workcraft.plugins.circuit.VisualCircuit;
import org.workcraft.plugins.circuit.VisualContact;
import org.workcraft.plugins.circuit.utils.CircuitUtils;
import org.workcraft.utils.Hierarchy;

import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.*;

/**
 * Keeps comments next to their nearest components. Those far from all components are moved to the driver pin, if they
 * are next to a wire, or above or below the circuit otherwise, e.g. titles. It must be created before the layout
 * changes components and wires.
 */
class CommentPlacer {

    private static final double MAX_ATTACHED_DISTANCE = 3.0;
    private static final double MAX_WIRE_DISTANCE = 1.0;
    private static final double WIRE_NAME_OFFSET = 0.25;
    /** More than the distance for attached comments, so that the next layout does not attach them. */
    private static final double DETACHED_DISTANCE = 4.0;
    private static final double DETACHED_SPACING = 1.0;

    private record Attachment(VisualComponent component, Point2D offset) {
    }

    private final VisualCircuit circuit;
    private final Collection<VisualComponent> components = new ArrayList<>();
    private final Map<VisualComment, Attachment> attachments = new LinkedHashMap<>();
    private final Map<VisualComment, VisualContact> wireNameToDriver = new LinkedHashMap<>();
    private final List<VisualComment> commentsAbove = new ArrayList<>();
    private final List<VisualComment> commentsBelow = new ArrayList<>();

    CommentPlacer(VisualCircuit circuit) {
        this.circuit = circuit;
        components.addAll(circuit.getVisualPorts());
        components.addAll(circuit.getVisualFunctionComponents());
        List<VisualComment> comments = new ArrayList<>(
                Hierarchy.getDescendantsOfType(circuit.getRoot(), VisualComment.class));

        comments.sort(Comparator.comparingDouble(VisualComment::getRootSpaceY)
                .thenComparingDouble(VisualComment::getRootSpaceX));

        Rectangle2D area = getArea();
        for (VisualComment comment : comments) {
            VisualComponent component = getNearestComponentOrNull(comment);
            VisualContact driver = (component == null) ? getDriverOfNearestWireOrNull(comment) : null;
            if (component != null) {
                Point2D offset = new Point2D.Double(comment.getRootSpaceX() - component.getRootSpaceX(),
                        comment.getRootSpaceY() - component.getRootSpaceY());

                attachments.put(comment, new Attachment(component, offset));
            } else if (driver != null) {
                wireNameToDriver.put(comment, driver);
            } else if ((area != null) && (comment.getRootSpaceY() < area.getCenterY())) {
                commentsAbove.add(comment);
            } else {
                commentsBelow.add(comment);
            }
        }
    }

    private VisualComponent getNearestComponentOrNull(VisualComment comment) {
        Rectangle2D commentBounds = getCommentBounds(comment);
        VisualComponent result = null;
        double minDistance = MAX_ATTACHED_DISTANCE;
        for (VisualComponent component : components) {
            double distance = getDistance(commentBounds, getComponentBounds(component));
            if (distance < minDistance) {
                minDistance = distance;
                result = component;
            }
        }
        return result;
    }

    private VisualContact getDriverOfNearestWireOrNull(VisualComment comment) {
        Rectangle2D bounds = getCommentBounds(comment);
        Point2D center = new Point2D.Double(bounds.getCenterX(), bounds.getCenterY());
        VisualConnection nearestConnection = null;
        double minDistance = MAX_WIRE_DISTANCE;
        for (VisualConnection connection
                : Hierarchy.getDescendantsOfType(circuit.getRoot(), VisualConnection.class)) {

            Point2D point = TransformHelper.getTransformToRoot(connection).transform(
                    ConnectionHelper.getNearestLocationOnConnection(connection, center), null);

            double distance = getDistance(bounds, new Rectangle2D.Double(point.getX(), point.getY(), 0.0, 0.0));
            if (distance < minDistance) {
                minDistance = distance;
                nearestConnection = connection;
            }
        }
        if (nearestConnection == null) {
            return null;
        }
        Contact driver = CircuitUtils.findDriver(circuit.getMathModel(), nearestConnection.getReferencedConnection(), false);
        return circuit.getVisualComponent(driver, VisualContact.class);
    }

    /**
     * Returns the distance between the closest points of the borders.
     */
    private static double getDistance(Rectangle2D first, Rectangle2D second) {
        double dx = Math.max(first.getMinX() - second.getMaxX(), second.getMinX() - first.getMaxX());
        double dy = Math.max(first.getMinY() - second.getMaxY(), second.getMinY() - first.getMaxY());
        return Math.hypot(Math.max(dx, 0.0), Math.max(dy, 0.0));
    }

    /**
     * Reserves space for the comments in the blocks of their components.
     */
    void reserveSpace(Map<VisualComponent, ComponentBlock> componentToBlock) {
        wireNameToDriver.forEach(this::attachWireName);
        attachments.forEach((comment, attachment) -> componentToBlock.get(attachment.component()).addSpace(
                attachment.component(),
                BoundingBoxHelper.move(comment.getBoundingBoxInLocalSpace(), attachment.offset())));
    }

    /**
     * Attaches the comment above the wire of the driver pin, after the other comments there. The layout makes all
     * drivers face right.
     */
    private void attachWireName(VisualComment comment, VisualContact driver) {
        VisualComponent component = driver.isPort() ? driver : (VisualComponent) driver.getParent();
        Point2D pin = driver.isPort() ? new Point2D.Double() : driver.getPosition();
        Rectangle2D bb = comment.getBoundingBoxInLocalSpace();
        double x = pin.getX() + WIRE_NAME_OFFSET - bb.getMinX();
        double y = pin.getY() - WIRE_NAME_OFFSET - bb.getMaxY();
        while (isOccupied(component, BoundingBoxHelper.move(bb, new Point2D.Double(x, y)))) {
            x += WIRE_NAME_OFFSET;
        }
        attachments.put(comment, new Attachment(component, new Point2D.Double(x, y)));
    }

    private boolean isOccupied(VisualComponent component, Rectangle2D area) {
        return attachments.entrySet().stream()
                .filter(entry -> entry.getValue().component() == component)
                .anyMatch(entry -> area.intersects(BoundingBoxHelper.move(
                        entry.getKey().getBoundingBoxInLocalSpace(), entry.getValue().offset())));
    }

    /**
     * Places the comments when all components are in place.
     */
    void place() {
        attachments.forEach((comment, attachment) -> comment.setRootSpacePosition(new Point2D.Double(
                attachment.component().getRootSpaceX() + attachment.offset().getX(),
                attachment.component().getRootSpaceY() + attachment.offset().getY())));

        Rectangle2D area = getArea();
        if (area != null) {
            double y = area.getMinY() - DETACHED_DISTANCE;
            for (VisualComment comment : commentsAbove.reversed()) {
                Rectangle2D bb = comment.getBoundingBoxInLocalSpace();
                comment.setRootSpacePosition(new Point2D.Double(area.getCenterX() - bb.getCenterX(), y - bb.getMaxY()));
                y -= bb.getHeight() + DETACHED_SPACING;
            }
            y = area.getMaxY() + DETACHED_DISTANCE;
            for (VisualComment comment : commentsBelow) {
                Rectangle2D bb = comment.getBoundingBoxInLocalSpace();
                comment.setRootSpacePosition(new Point2D.Double(area.getCenterX() - bb.getCenterX(), y - bb.getMinY()));
                y += bb.getHeight() + DETACHED_SPACING;
            }
        }
    }

    /**
     * Returns the area of the components and their comments, or null if there are no components.
     */
    private Rectangle2D getArea() {
        Rectangle2D area = null;
        for (VisualComponent component : components) {
            area = BoundingBoxHelper.union(area, getComponentBounds(component));
        }
        for (VisualComment comment : attachments.keySet()) {
            area = BoundingBoxHelper.union(area, getCommentBounds(comment));
        }
        return area;
    }

    private static Rectangle2D getComponentBounds(VisualComponent component) {
        return BoundingBoxHelper.move(ComponentBlock.getBounds(component), component.getRootSpacePosition());
    }

    private static Rectangle2D getCommentBounds(VisualComment comment) {
        return BoundingBoxHelper.move(comment.getBoundingBoxInLocalSpace(), comment.getRootSpacePosition());
    }

}
