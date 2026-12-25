package org.workcraft.plugins.circuit.routing.impl;

import org.workcraft.plugins.circuit.routing.basic.CellState;
import org.workcraft.plugins.circuit.routing.basic.IndexedPoint;
import org.workcraft.plugins.circuit.routing.basic.RouterConnection;
import org.workcraft.plugins.circuit.routing.basic.RouterPort;

/**
 * For given cells and requested movement this class returns movement cost or
 * whether the movement is event possible.
 */
public class CellAnalyser {

    private static final double BUSY_COST = 1000.0;
    private static final double CROSSING_COST = 15.0;
    private static final double CLOSE_COST_FACTOR = 0.5;

    private final RouterCells cells;

    private final CoordinatesRegistry coordinatesRegistry;

    private RouteTree tree;
    private IndexedPoint sourcePoint;
    private RouterPort sourcePort;
    private IndexedPoint destinationPoint;
    private RouterPort destinationPort;

    public CellAnalyser(CoordinatesRegistry coordinatesRegistry) {
        this.coordinatesRegistry = coordinatesRegistry;
        cells = coordinatesRegistry.getRouterCells();
    }

    private boolean isMovementPossible(int x, int y, int dx, int dy) {
        assert sourcePoint != null && destinationPoint != null : "source and destination must be known";
        assert dx != 0 || dy != 0 : "Has to move in x or y direction";
        assert dx == 0 || dy == 0 : "Diagonal movement is not allowed";
        assert Math.abs(dx) < 2 && Math.abs(dy) < 2 : "The movement length over more than 1 cell is not allowed";

        final int targetX = x + dx;
        final int targetY = y + dy;

        if (cells.isForeignPin(targetX, targetY, sourcePort)) {
            return false;
        }

        if (dx != 0) {
            if (isSameHorizontalSource(x, y) && isSameHorizontalSource(targetX, targetY)) {
                return true;
            }
        }

        if (dy != 0) {
            if (isSameVerticalSource(x, y) && isSameVerticalSource(targetX, targetY)) {
                return true;
            }
        }

        if (dx != 0) {
            if (isForeignHorizontalSource(targetX, targetY)) {
                return false;
            }

            if (isBlockedHorizontally(x, y)) {
                return false;
            }

            if (isBlockedHorizontally(targetX, targetY)) {
                return false;
            }
        }

        if (dy != 0) {
            if (isForeignVerticalSource(targetX, targetY)) {
                return false;
            }

            if (isBlockedVertically(x, y)) {
                return false;
            }

            if (isBlockedVertically(targetX, targetY)) {
                return false;
            }
        }

        return true;
    }

    private boolean isForeignVerticalSource(int x, int y) {
        return cells.getVerticalSourcePort(x, y) != null && !sourcePort.equals(cells.getVerticalSourcePort(x, y));
    }

    private boolean isForeignHorizontalSource(int x, int y) {
        return cells.getHorizontalSourcePort(x, y) != null && !sourcePort.equals(cells.getHorizontalSourcePort(x, y));
    }

    private boolean isSameVerticalSource(int x, int y) {
        return sourcePort.equals(cells.getVerticalSourcePort(x, y));
    }

    private boolean isSameHorizontalSource(int x, int y) {
        return sourcePort.equals(cells.getHorizontalSourcePort(x, y));
    }

    private boolean isBlockedHorizontally(int x, int y) {
        if (isSameHorizontalSource(x, y)) {
            return false;
        }

        boolean isBlocked = cells.isMarked(x, y, CellState.HORIZONTAL_BLOCK);
        boolean isPrivate = (y != destinationPoint.getY()) && (y != sourcePoint.getY())
                && cells.isMarked(x, y, CellState.HORIZONTAL_PRIVATE);
        return isBlocked || isPrivate;
    }

    private boolean isBlockedVertically(int x, int y) {
        if (isSameVerticalSource(x, y)) {
            return false;
        }
        boolean isBlocked = cells.isMarked(x, y, CellState.VERTICAL_BLOCK);
        boolean isPrivate = (x != destinationPoint.getX()) && (x != sourcePoint.getX())
                && cells.isMarked(x, y, CellState.VERTICAL_PRIVATE);
        return isBlocked || isPrivate;
    }

    /**
     * Returns the cost of moving to the neighbour cell inside the grid, or infinity if it is not possible.
     */
    public double getMovementCost(int lastX, int lastY, int x, int y, int dx, int dy) {
        if (!isMovementPossible(x, y, dx, dy)) {
            return Double.POSITIVE_INFINITY;
        }

        double cost = 0;

        int targetX = x + dx;
        int targetY = y + dy;
        if (cells.isMarked(targetX, targetY, CellState.BUSY)) {
            cost += BUSY_COST;
        }

        // The first step from a pin follows its direction and is kept free for its net, unless there is no other way
        if (isAgainstPins(x, y, dx, dy)) {
            cost += BUSY_COST;
        }

        if ((dx != 0) ? isForeignVerticalSource(targetX, targetY) : isForeignHorizontalSource(targetX, targetY)) {
            cost += CROSSING_COST;
        }

        final boolean hasTurned = (x - lastX) != dx || (y - lastY) != dy;

        if (hasTurned) {
            cost += 3.0;
        }

        if (!isBlockedHorizontally(lastX, lastY) && isBlockedHorizontally(x, y)) {
            cost += 3.0;
        }

        if (!isBlockedVertically(lastX, lastY) && isBlockedVertically(x, y)) {
            cost += 3.0;
        }

        double distance = coordinatesRegistry.getXCoords().getDistance(x, targetX)
                + coordinatesRegistry.getYCoords().getDistance(y, targetY);

        // Wires use the free space instead of running next to each other
        boolean isClose = isNextToForeignWire(targetX, targetY, dy, dx) || isNextToForeignWire(targetX, targetY, -dy, -dx);
        return cost + distance * (isClose ? 1.0 + CLOSE_COST_FACTOR : 1.0);
    }

    /**
     * Returns true if a wire of another net goes along the movement in the neighbour cell across it.
     */
    private boolean isNextToForeignWire(int x, int y, int acrossX, int acrossY) {
        int nextX = x + acrossX;
        int nextY = y + acrossY;
        if ((nextX < 0) || (nextX >= coordinatesRegistry.getXCoords().size())
                || (nextY < 0) || (nextY >= coordinatesRegistry.getYCoords().size())) {

            return false;
        }
        return (acrossX == 0) ? isForeignHorizontalSource(nextX, nextY) : isForeignVerticalSource(nextX, nextY);
    }

    private boolean isAgainstPins(int x, int y, int dx, int dy) {
        int targetX = x + dx;
        int targetY = y + dy;
        boolean isHorizontal = dx != 0;
        int acrossPin = isHorizontal ? CellState.VERTICAL_PIN : CellState.HORIZONTAL_PIN;
        return cells.isMarked(targetX, targetY, acrossPin)
                || cells.isForeignPinExit(targetX, targetY, isHorizontal, sourcePort)
                || isBehindPin(x, y, dx, dy, destinationPoint, destinationPort)
                || isBehindPin(targetX, targetY, -dx, -dy, sourcePoint, sourcePort);
    }

    private static boolean isBehindPin(int x, int y, int dx, int dy, IndexedPoint pinPoint, RouterPort pin) {
        return (x == pinPoint.getX()) && (y == pinPoint.getY())
                && ((dx != pin.getDirection().getDx()) || (dy != pin.getDirection().getDy()));
    }

    /**
     * Returns the cost of the shortest way to the area of the tree without turns and obstacles, so the actual cost
     * is never less.
     */
    public double getMinCostToTree(int x, int y) {
        int treeX = tree.getNearestX(x);
        int treeY = tree.getNearestY(y);
        if ((x == treeX) && (y == treeY)) {
            return 0.0;
        }
        double cost = !tree.hasRoutes() && cells.isMarked(treeX, treeY, CellState.BUSY) ? BUSY_COST : 0.0;
        return cost + coordinatesRegistry.getXCoords().getDistance(x, treeX)
                + coordinatesRegistry.getYCoords().getDistance(y, treeY);
    }

    public void initialise(RouterConnection connection, RouteTree tree) {
        this.tree = tree;
        sourcePoint = coordinatesRegistry.getIndexedCoordinate(connection.getSource().getLocation());
        destinationPoint = coordinatesRegistry.getIndexedCoordinate(connection.getDestination().getLocation());

        sourcePort = connection.getSource();
        destinationPort = connection.getDestination();
    }

}
