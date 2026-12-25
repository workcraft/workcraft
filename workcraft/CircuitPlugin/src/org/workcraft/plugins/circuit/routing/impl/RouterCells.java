package org.workcraft.plugins.circuit.routing.impl;

import org.workcraft.plugins.circuit.routing.basic.CellState;
import org.workcraft.plugins.circuit.routing.basic.IndexedInterval;
import org.workcraft.plugins.circuit.routing.basic.RouterPort;

import java.util.Arrays;

/**
 * Representation of router cells that are used to find routes.
 */
public class RouterCells {

    /** Router cell states. */
    public final int[][] cells;

    /** source port related to this cell. */
    public final RouterPort[][] verticalSourcePorts;
    public final RouterPort[][] horizontalSourcePorts;

    /** source port of the net whose pin is in this cell or too close to it. */
    private final RouterPort[][] pinSourcePorts;

    /** source ports of the nets whose wires go along the first step from a pin. */
    private final RouterPort[][] horizontalExitSourcePorts;
    private final RouterPort[][] verticalExitSourcePorts;

    public RouterCells(int width, int height) {
        horizontalExitSourcePorts = new RouterPort[width][height];
        verticalExitSourcePorts = new RouterPort[width][height];
        pinSourcePorts = new RouterPort[width][height];
        cells = new int[width][height];
        verticalSourcePorts = new RouterPort[width][height];
        horizontalSourcePorts = new RouterPort[width][height];
    }

    /**
     * Copies the cells to add other routes. The pins are shared, as routes do not change them.
     */
    public RouterCells(RouterCells other) {
        horizontalExitSourcePorts = other.horizontalExitSourcePorts;
        verticalExitSourcePorts = other.verticalExitSourcePorts;
        pinSourcePorts = other.pinSourcePorts;
        cells = Arrays.stream(other.cells).map(int[]::clone).toArray(int[][]::new);
        verticalSourcePorts = copy(other.verticalSourcePorts);
        horizontalSourcePorts = copy(other.horizontalSourcePorts);
    }

    private static RouterPort[][] copy(RouterPort[][] sourcePorts) {
        return Arrays.stream(sourcePorts).map(RouterPort[]::clone).toArray(RouterPort[][]::new);
    }

    public boolean isMarked(int x, int y, int value) {
        return (cells[x][y] & value) != 0;
    }

    public void mark(IndexedInterval hInterval, IndexedInterval vInterval, int value) {
        if (hInterval == null || vInterval == null) {
            return;
        }
        mark(hInterval.getFrom(), vInterval.getFrom(), hInterval.getTo(), vInterval.getTo(), value);
    }

    public void mark(int x1, int y1, int x2, int y2, int value) {
        if (value == 0) {
            return;
        }

        for (int y = y1; y <= y2; y++) {
            for (int x = x1; x <= x2; x++) {
                cells[x][y] |= value;
            }
        }
    }

    public void unmark(int x1, int y1, int x2, int y2, int value) {
        if (value == 0) {
            return;
        }

        for (int y = y1; y <= y2; y++) {
            for (int x = x1; x <= x2; x++) {
                cells[x][y] &= (~value);
            }
        }
    }

    public void unmark(IndexedInterval hInterval, IndexedInterval vInterval, int value) {
        if (hInterval == null || vInterval == null) {
            return;
        }
        unmark(hInterval.getFrom(), vInterval.getFrom(), hInterval.getTo(), vInterval.getTo(), value);
    }

    public void markSourcePorts(IndexedInterval hInterval, IndexedInterval vInterval, RouterPort sourcePort) {
        if (hInterval == null || vInterval == null) {
            return;
        }
        markSourcePorts(hInterval.getFrom(), vInterval.getFrom(), hInterval.getTo(), vInterval.getTo(), sourcePort);
    }

    public void markSourcePorts(int x1, int y1, int x2, int y2, RouterPort sourcePort) {
        for (int y = y1; y <= y2; y++) {
            for (int x = x1; x <= x2; x++) {
                if (x1 == x2) {
                    verticalSourcePorts[x][y] = sourcePort;
                }
                if (y1 == y2) {
                    horizontalSourcePorts[x][y] = sourcePort;
                }
            }
        }
    }

    public void markPin(IndexedInterval hInterval, IndexedInterval vInterval, RouterPort sourcePort) {
        for (int x = hInterval.getFrom(); x <= hInterval.getTo(); x++) {
            for (int y = vInterval.getFrom(); y <= vInterval.getTo(); y++) {
                pinSourcePorts[x][y] = sourcePort;
            }
        }
    }

    public boolean isForeignPin(int x, int y, RouterPort sourcePort) {
        return (pinSourcePorts[x][y] != null) && (pinSourcePorts[x][y] != sourcePort);
    }

    public void markPinExit(IndexedInterval hInterval, IndexedInterval vInterval, boolean isHorizontal,
            RouterPort sourcePort) {

        RouterPort[][] exitSourcePorts = isHorizontal ? horizontalExitSourcePorts : verticalExitSourcePorts;
        for (int x = hInterval.getFrom(); x <= hInterval.getTo(); x++) {
            for (int y = vInterval.getFrom(); y <= vInterval.getTo(); y++) {
                exitSourcePorts[x][y] = sourcePort;
            }
        }
    }

    public boolean isForeignPinExit(int x, int y, boolean isHorizontal, RouterPort sourcePort) {
        RouterPort exitSourcePort = (isHorizontal ? horizontalExitSourcePorts : verticalExitSourcePorts)[x][y];
        return (exitSourcePort != null) && (exitSourcePort != sourcePort);
    }

    public RouterPort getVerticalSourcePort(int x, int y) {
        return verticalSourcePorts[x][y];
    }

    public RouterPort getHorizontalSourcePort(int x, int y) {
        return horizontalSourcePorts[x][y];
    }

    public void markBusy(IndexedInterval hInterval, IndexedInterval vInterval) {
        mark(hInterval, vInterval, CellState.BUSY);
    }

    public void unmarkBusy(IndexedInterval hInterval, IndexedInterval vInterval) {
        unmark(hInterval, vInterval, CellState.BUSY);
    }

}
