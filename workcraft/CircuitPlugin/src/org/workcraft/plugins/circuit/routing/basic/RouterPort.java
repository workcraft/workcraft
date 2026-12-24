package org.workcraft.plugins.circuit.routing.basic;

/**
 * Class representing a separate port used as a start or end of any route.
 */
public final class RouterPort {

    /** Direction of the port. */
    private final PortDirection direction;

    /** Location of the port. */
    private final Point location;

    public RouterPort(PortDirection direction, Point location) {
        if (direction == null || location == null) {
            throw new IllegalArgumentException();
        }
        this.direction = direction;
        this.location = location;
    }

    @Override
    public int hashCode() {
        int prime = 31;
        int result = 1;
        result = prime * result + getDirection().hashCode();
        result = prime * result + getLocation().hashCode();
        return result;
    }

    @Override
    public String toString() {
        return "Port [direction=" + getDirection() + ", location=" + getLocation() + "]";
    }

    public PortDirection getDirection() {
        return direction;
    }

    public Point getLocation() {
        return location;
    }

}
