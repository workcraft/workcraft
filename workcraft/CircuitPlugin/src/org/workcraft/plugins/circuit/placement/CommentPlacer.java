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
 * are next to a wire, or above or below the circuit otherwise, e.g. titles. Comments inside a page stay close to its
 * components, so that its frame is not stretched. It must be created before the layout changes components and wires.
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
            boolean isNear = (component != null) && (getDistance(comment, component) < MAX_ATTACHED_DISTANCE);
            VisualContact driver = isNear ? null : getDriverOfNearestWireOrNull(comment);
            if (driver != null) {
                wireNameToDriver.put(comment, driver);
            } else if (isNear || ((component != null) && (comment.getParent() != circuit.getRoot()))) {
                attachments.put(comment, new Attachment(component, getNearOffset(comment, component)));
            } else if ((area != null) && (comment.getRootSpaceY() < area.getCenterY())) {
                commentsAbove.add(comment);
            } else {
                commentsBelow.add(comment);
            }
        }
    }

    /**
     * Returns the nearest component in the same page as the comment, or in the pages inside it.
     */
    private VisualComponent getNearestComponentOrNull(VisualComment comment) {
        return components.stream()
                .filter(component -> Hierarchy.isDescendant(component, comment.getParent()))
                .min(Comparator.comparingDouble(component -> getDistance(comment, component)))
                .orElse(null);
    }

    /**
     * Returns the offset of the comment from the component, reduced if the comment is too far.
     */
    private static Point2D getNearOffset(VisualComment comment, VisualComponent component) {
        Point2D gap = getGap(getCommentBounds(comment), getComponentBounds(component));
        double excess = Math.max(0.0, 1.0 - MAX_ATTACHED_DISTANCE / gap.distance(0.0, 0.0));
        return new Point2D.Double(comment.getRootSpaceX() - component.getRootSpaceX() - excess * gap.getX(),
                comment.getRootSpaceY() - component.getRootSpaceY() - excess * gap.getY());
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
        VisualContact result = circuit.getVisualComponent(driver, VisualContact.class);
        return Hierarchy.isDescendant(result, comment.getParent()) ? result : null;
    }

    private static double getDistance(VisualComment comment, VisualComponent component) {
        return getDistance(getCommentBounds(comment), getComponentBounds(component));
    }

    private static double getDistance(Rectangle2D first, Rectangle2D second) {
        return getGap(first, second).distance(0.0, 0.0);
    }

    /**
     * Returns the vector between the closest points of the borders, from the second rectangle to the first one.
     */
    private static Point2D getGap(Rectangle2D first, Rectangle2D second) {
        return new Point2D.Double(
                Math.max(first.getMinX() - second.getMaxX(), 0.0) - Math.max(second.getMinX() - first.getMaxX(), 0.0),
                Math.max(first.getMinY() - second.getMaxY(), 0.0) - Math.max(second.getMinY() - first.getMaxY(), 0.0));
    }

    /**
     * Reserves space for the comments in the blocks of their components.
     */
    void reserveSpace(Map<VisualComponent, ComponentBlock> componentToBlock) {
        attachments.forEach((comment, attachment) -> {
            ComponentBlock block = componentToBlock.get(attachment.component());
            if (block != null) {
                block.addSpace(attachment.component(),
                        BoundingBoxHelper.move(comment.getBoundingBoxInLocalSpace(), attachment.offset()));
            }
        });
    }

    void attachWireNames() {
        wireNameToDriver.forEach(this::attachWireName);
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
