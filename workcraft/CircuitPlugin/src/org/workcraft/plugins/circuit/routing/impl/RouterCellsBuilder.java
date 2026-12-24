package org.workcraft.plugins.circuit.routing.impl;

import org.workcraft.plugins.circuit.routing.basic.CellState;
import org.workcraft.plugins.circuit.routing.basic.Coordinate;
import org.workcraft.plugins.circuit.routing.basic.IndexedInterval;
import org.workcraft.plugins.circuit.routing.basic.Line;
import org.workcraft.plugins.circuit.routing.basic.Point;
import org.workcraft.plugins.circuit.routing.basic.PortDirection;
import org.workcraft.plugins.circuit.routing.basic.Rectangle;
import org.workcraft.plugins.circuit.routing.basic.RouterConnection;
import org.workcraft.plugins.circuit.routing.basic.RouterPort;

/**
 * Service class producing {@link RouterCells} from given
 * {@link CoordinatesRegistry} and {@link RouterTask}.
 */
public class RouterCellsBuilder {

    /** Space for wires on the left and right of components. */
    public static final double OBSTACLE_MARGIN = 0.2;

    /** Tracks closer than this are the same for a wire. */
    static final double TRACK_MARGIN = 0.1;

    public static RouterCells buildRouterCells(CoordinatesRegistry coordRegistry, RouterTask routerTask) {
        RouterCells routerCells = new RouterCells(
                coordRegistry.getXCoords().size(),
                coordRegistry.getYCoords().size());

        markPrivate(coordRegistry, routerCells);
        markBusy(coordRegistry, routerCells, routerTask);
        markPins(coordRegistry, routerCells, routerTask);
        return routerCells;
    }

    private static void markPins(CoordinatesRegistry coordRegistry, RouterCells routerCells, RouterTask routerTask) {
        for (RouterPort port : routerTask.getPorts()) {
            markPin(coordRegistry, routerCells, port.getLocation(), port);
            markPinExit(coordRegistry, routerCells, port, port);
        }
        for (RouterConnection connection : routerTask.getConnections()) {
            RouterPort destination = connection.getDestination();
            markPin(coordRegistry, routerCells, destination.getLocation(), connection.getSource());
            markPinExit(coordRegistry, routerCells, destination, connection.getSource());
        }
    }

    private static void markPin(CoordinatesRegistry coordRegistry, RouterCells routerCells, Point location,
            RouterPort sourcePort) {

        double x = location.getX();
        double y = location.getY();
        routerCells.markPin(coordRegistry.getXCoords().getIndexedInterval(x - TRACK_MARGIN, x + TRACK_MARGIN),
                coordRegistry.getYCoords().getIndexedInterval(y - TRACK_MARGIN, y + TRACK_MARGIN), sourcePort);
    }

    private static void markPrivate(CoordinatesRegistry coordRegistry, RouterCells routerCells) {
        if (routerCells.cells.length == 0) {
            return;
        }
        int xlen = routerCells.cells.length;
        int ylen = routerCells.cells[0].length;
        int x = 0;
        for (Coordinate dx: coordRegistry.getXCoords().getValues()) {
            if (dx.isAccessible()) {
                routerCells.unmark(x, 0, x, ylen - 1, CellState.VERTICAL_PRIVATE);
            } else {
                routerCells.mark(x, 0, x, ylen - 1, CellState.VERTICAL_PRIVATE);
            }
            x++;
        }
        int y = 0;
        for (Coordinate dy: coordRegistry.getYCoords().getValues()) {
            if (dy.isAccessible()) {
                routerCells.unmark(0, y, xlen - 1, y, CellState.HORIZONTAL_PRIVATE);
            } else {
                routerCells.mark(0, y, xlen - 1, y, CellState.HORIZONTAL_PRIVATE);
            }
            y++;
        }
    }

    private static void markPinExit(CoordinatesRegistry coordRegistry, RouterCells routerCells, RouterPort pin,
            RouterPort sourcePort) {

        double step = CoordinatesRegistryBuilder.TRACK_STEP;
        PortDirection direction = pin.getDirection();
        double x1 = pin.getLocation().getX();
        double y1 = pin.getLocation().getY();
        double x2 = x1 + step * direction.getDx();
        double y2 = y1 + step * direction.getDy();
        IndexedCoordinates xCoords = coordRegistry.getXCoords();
        IndexedCoordinates yCoords = coordRegistry.getYCoords();
        routerCells.markPinExit(xCoords.getIndexedInterval(Math.min(x1, x2), Math.max(x1, x2)),
                yCoords.getIndexedInterval(Math.min(y1, y2), Math.max(y1, y2)), direction.isHorizontal(), sourcePort);

        routerCells.mark(xCoords.getIndexedIntervalExclusive(x1 - step, x1 + step),
                yCoords.getIndexedIntervalExclusive(y1 - step, y1 + step),
                direction.isHorizontal() ? CellState.HORIZONTAL_PIN : CellState.VERTICAL_PIN);
    }

    private static void markBusy(CoordinatesRegistry coordRegistry, RouterCells routerCells, RouterTask routerTask) {
        double verticalMargin = CoordinatesRegistryBuilder.TRACK_STEP;
        IndexedCoordinates xCoords = coordRegistry.getXCoords();
        IndexedCoordinates yCoords = coordRegistry.getYCoords();
        for (Rectangle rect: routerTask.getRectangles()) {
            IndexedInterval xInterval = xCoords.getIndexedIntervalExclusive(
                    rect.getX() - OBSTACLE_MARGIN, rect.getX() + rect.getWidth() + OBSTACLE_MARGIN);

            // Leave space for the name and label
            IndexedInterval yInterval = yCoords.getIndexedIntervalExclusive(
                    rect.getY() - verticalMargin, rect.getY() + rect.getHeight() + verticalMargin);

            routerCells.markBusy(xInterval, yInterval);
        }

        for (Line line: routerTask.getSegments()) {
            IndexedInterval xInt = xCoords.getIndexedInterval(line.getMinX(), line.getMaxX());
            IndexedInterval yInt = yCoords.getIndexedInterval(line.getMinY(), line.getMaxY());
            routerCells.markBusy(xInt, yInt);
        }
    }

}
