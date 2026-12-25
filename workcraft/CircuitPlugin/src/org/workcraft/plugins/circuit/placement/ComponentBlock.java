package org.workcraft.plugins.circuit.placement;

import org.workcraft.dom.visual.BoundingBoxHelper;
import org.workcraft.dom.visual.TransformHelper;
import org.workcraft.dom.visual.VisualComponent;
import org.workcraft.plugins.circuit.VisualContact;
import org.workcraft.utils.Hierarchy;

import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A component or port with the basic gates that drive its inputs, or the contents of a page, placed as one unit.
 */
class ComponentBlock {

    private final VisualComponent mainComponent;
    private final Map<VisualComponent, Point2D> componentOffsets = new LinkedHashMap<>();
    private final Rectangle2D bounds = new Rectangle2D.Double();

    private double x = 0.0;
    private double y = 0.0;

    ComponentBlock(VisualComponent mainComponent) {
        this.mainComponent = mainComponent;
        bounds.setRect(getBounds(mainComponent));
        componentOffsets.put(mainComponent, new Point2D.Double());
    }

    /**
     * Creates a block of components that are already placed relative to each other.
     */
    ComponentBlock(Collection<VisualComponent> components, Rectangle2D bounds) {
        mainComponent = null;
        this.bounds.setRect(bounds);
        components.forEach(component -> componentOffsets.put(component, component.getRootSpacePosition()));
    }

    void addComponent(VisualComponent component, Point2D offset) {
        componentOffsets.put(component, offset);
        addSpace(component, getBounds(component));
    }

    static Rectangle2D getBounds(VisualComponent component) {
        // Names and labels can be hidden, so they must not change the layout
        Rectangle2D result = component.getInternalBoundingBoxInLocalSpace();
        for (VisualContact contact : Hierarchy.getChildrenOfType(component, VisualContact.class)) {
            result.add(contact.getX(), contact.getY());
        }
        return result;
    }

    VisualComponent getMainComponent() {
        return mainComponent;
    }

    Rectangle2D getBounds() {
        return bounds;
    }

    Rectangle2D getPlacedBounds() {
        return BoundingBoxHelper.move(bounds, new Point2D.Double(x, y));
    }

    double getY() {
        return y;
    }

    void setY(double value) {
        y = value;
    }

    Point2D getContactOffset(VisualContact contact) {
        if (contact.isPort()) {
            return componentOffsets.get(contact);
        }
        Point2D offset = componentOffsets.get((VisualComponent) contact.getParent());
        return new Point2D.Double(offset.getX() + contact.getX(), offset.getY() + contact.getY());
    }

    /**
     * Reserves space for a replica to the left of the contact.
     */
    void addReplica(VisualContact contact, double width) {
        Point2D offset = getContactOffset(contact);
        bounds.add(offset.getX() - width, offset.getY());
    }

    /**
     * Reserves space at the given position relative to the component.
     */
    void addSpace(VisualComponent component, Rectangle2D area) {
        bounds.add(BoundingBoxHelper.move(area, componentOffsets.get(component)));
    }

    void placeComponents(double x) {
        this.x = x;
        componentOffsets.forEach((component, offset) -> component.setRootSpacePosition(new Point2D.Double(
                TransformHelper.snapP5(x + offset.getX()), y + offset.getY())));
    }

}
