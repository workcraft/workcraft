package org.workcraft.plugins.circuit.routing.impl;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;

import org.workcraft.plugins.circuit.CircuitLayoutSettings;
import org.workcraft.plugins.circuit.routing.basic.CellState;
import org.workcraft.plugins.circuit.routing.basic.IndexedInterval;
import org.workcraft.plugins.circuit.routing.basic.IndexedPoint;
import org.workcraft.plugins.circuit.routing.basic.Line;
import org.workcraft.plugins.circuit.routing.basic.Point;
import org.workcraft.plugins.circuit.routing.basic.RouterConnection;
import org.workcraft.plugins.circuit.routing.basic.RouterPort;

public abstract class AbstractRoutingAlgorithm {

    private static final int MAX_REORDERED_CONNECTIONS = 8;

    protected CellAnalyser analyser;
    protected RouterTask task;
    protected CoordinatesRegistry coordinates;

    protected int width;
    protected int height;

    /** Total cost of the routes tried together, infinite if one of them is not found. */
    protected double totalCost;

    private RouterCells cellsWithoutRoutes;

    /**
     * Routes the connections of the task, or returns null if cancelled.
     */
    public List<Route> routeOrNull(RouterTask task, CoordinatesRegistry coordinates,
            BooleanSupplier cancelRequested) {

        this.task = task;
        this.coordinates = coordinates;

        width = coordinates.getXCoordinates().size();
        height = coordinates.getYCoordinates().size();
        analyser = new CellAnalyser(coordinates);

        Map<RouterConnection, Route> routes = findRoutesOrNull(task.getConnections(), cancelRequested);
        if ((routes == null) || !rerouteNets(routes, cancelRequested)) {
            return null;
        }
        return new ArrayList<>(routes.values());
    }

    /**
     * Routes the nets again when all the others are in place, as the first routes could not avoid crossing later ones.
     * This is repeated, as the other nets move too.
     *
     * @return false if cancelled
     */
    private boolean rerouteNets(Map<RouterConnection, Route> routes, BooleanSupplier cancelRequested) {
        Map<RouterPort, List<RouterConnection>> sourceToConnections = new LinkedHashMap<>();
        for (RouterConnection connection : routes.keySet()) {
            sourceToConnections.computeIfAbsent(connection.getSource(), key -> new ArrayList<>()).add(connection);
        }
        cellsWithoutRoutes = RouterCellsBuilder.buildRouterCells(coordinates, task);
        List<List<RouterConnection>> nets = new ArrayList<>(sourceToConnections.values());
        return rerouteEachNet(nets, routes, cancelRequested)
                && rerouteCrossedPairs(nets, routes, cancelRequested)
                && rerouteEachNet(nets, routes, cancelRequested);
    }

    private boolean rerouteEachNet(List<List<RouterConnection>> nets, Map<RouterConnection, Route> routes,
            BooleanSupplier cancelRequested) {

        for (List<RouterConnection> net : nets) {
            if (!rerouteInBestOrder(getOrders(net), routes, cancelRequested)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Routes together the nets that cross each other more than once: none of them can move if the other is in its way.
     */
    private boolean rerouteCrossedPairs(List<List<RouterConnection>> nets, Map<RouterConnection, Route> routes,
            BooleanSupplier cancelRequested) {

        for (int i = 0; i < nets.size(); i++) {
            for (List<RouterConnection> otherNet : nets.subList(i + 1, nets.size())) {
                List<RouterConnection> net = nets.get(i);
                if ((getCrossingCount(net, otherNet, routes) > 1)
                        && !rerouteInBestOrder(List.of(join(net, otherNet), join(otherNet, net)), routes, cancelRequested)) {

                    return false;
                }
            }
        }
        return true;
    }

    private static int getCrossingCount(List<RouterConnection> net, List<RouterConnection> otherNet,
            Map<RouterConnection, Route> routes) {

        // The routes of a net share segments, so the same crossing can be found several times
        Set<Point> crossings = new HashSet<>();
        for (RouterConnection connection : net) {
            for (RouterConnection otherConnection : otherNet) {
                crossings.addAll(routes.get(connection).getCrossings(routes.get(otherConnection)));
            }
        }
        return crossings.size();
    }

    private static List<RouterConnection> join(List<RouterConnection> first, List<RouterConnection> second) {
        List<RouterConnection> result = new ArrayList<>(first);
        result.addAll(second);
        return result;
    }

    /**
     * Replaces the routes of the given connections by the cheapest ones found when trying each of the orders.
     *
     * @return false if cancelled
     */
    private boolean rerouteInBestOrder(List<List<RouterConnection>> orders, Map<RouterConnection, Route> routes,
            BooleanSupplier cancelRequested) {

        RouterCells cells = new RouterCells(cellsWithoutRoutes);
        Set<RouterConnection> connections = new HashSet<>(orders.getFirst());
        routes.forEach((connection, route) -> {
            if (!connections.contains(connection)) {
                markBlockedCells(route, cells);
            }
        });

        Map<RouterConnection, Route> bestRoutes = Map.of();
        double bestCost = Double.POSITIVE_INFINITY;
        for (List<RouterConnection> order : orders) {
            coordinates.setRouterCells(new RouterCells(cells));
            analyser = new CellAnalyser(coordinates);
            totalCost = 0.0;
            Map<RouterConnection, Route> orderRoutes = findRoutesOrNull(order, cancelRequested);
            if (orderRoutes == null) {
                return false;
            }
            if (totalCost < bestCost) {
                bestRoutes = orderRoutes;
                bestCost = totalCost;
            }
        }
        // The previous routes stay if there is no order to route everything
        routes.putAll(bestRoutes);
        return true;
    }

    /**
     * Returns the given order and those with one of the connections moved to the end, where it branches off the others
     * instead of deciding their way.
     */
    private static List<List<RouterConnection>> getOrders(List<RouterConnection> connections) {
        List<List<RouterConnection>> orders = new ArrayList<>();
        orders.add(connections);
        if (connections.size() <= MAX_REORDERED_CONNECTIONS) {
            for (RouterConnection connection : connections.subList(0, connections.size() - 1)) {
                List<RouterConnection> order = new ArrayList<>(connections);
                order.remove(connection);
                order.add(connection);
                orders.add(order);
            }
        }
        return orders;
    }

    private Map<RouterConnection, Route> findRoutesOrNull(Collection<RouterConnection> connections,
            BooleanSupplier cancelRequested) {

        Map<RouterConnection, Route> routes = new LinkedHashMap<>();
        Map<RouterPort, RouteTree> sourceToTree = new HashMap<>();
        for (RouterConnection connection : connections) {
            if (cancelRequested.getAsBoolean()) {
                return null;
            }
            IndexedPoint sourcePoint = coordinates.getIndexedCoordinate(connection.getSource().getLocation());
            RouteTree tree = sourceToTree.computeIfAbsent(connection.getSource(), key -> new RouteTree(sourcePoint));
            Route route = findRoute(connection, tree);
            markBlockedCells(route, coordinates.getRouterCells());
            routes.put(connection, route);
        }
        return routes;
    }

    private Route findRoute(RouterConnection connection, RouteTree tree) {
        analyser.initialise(connection, tree);
        IndexedPoint destinationPoint = coordinates.getIndexedCoordinate(connection.getDestination().getLocation());
        List<IndexedPoint> path = findPathOrNull(tree, destinationPoint);
        Route route = new Route(connection.getSource(), connection.getDestination());
        if (path == null) {
            totalCost = Double.POSITIVE_INFINITY;
            route.setRouteFound(false);
            route.add(connection.getSource().getLocation());
            route.add(connection.getDestination().getLocation());
        } else {
            tree.addPath(path);
            path = getCleanPath(path);
            augmentRouteSegments(route, path);
            route.setRouteFound(true);
        }
        return route;
    }

    private void markBlockedCells(Route route, RouterCells cells) {
        if (!route.isRouteFound()) {
            return;
        }
        for (int i = 1; i < route.getPoints().size(); i++) {
            Point from = route.getPoints().get(i - 1);
            Point to = route.getPoints().get(i);
            Line segment = new Line(from.getX(), from.getY(), to.getX(), to.getY());
            markBlockedSegment(coordinates, cells, segment, route.source);
        }
    }

    private void markBlockedSegment(CoordinatesRegistry coordinatesRegistry, RouterCells routerCells,
            Line segment, RouterPort sourcePort) {

        double x1 = Math.min(segment.getX1(), segment.getX2());
        double x2 = Math.max(segment.getX1(), segment.getX2());
        double y1 = Math.min(segment.getY1(), segment.getY2());
        double y2 = Math.max(segment.getY1(), segment.getY2());
        double margin = 0.5 * CircuitLayoutSettings.getChannelWidth();
        IndexedCoordinates xCoords = coordinatesRegistry.getXCoords();
        IndexedCoordinates yCoords = coordinatesRegistry.getYCoords();

        IndexedInterval xInclusive = xCoords.getIndexedInterval(x1, x2);
        IndexedInterval xWithMarginExclusive = xCoords.getIndexedIntervalExclusive(x1 - margin, x2 + margin);
        IndexedInterval xWithMarginInclusive = xCoords.getIndexedInterval(x1 - margin, x2 + margin);

        IndexedInterval yInclusive = yCoords.getIndexedInterval(y1, y2);
        IndexedInterval yWithMarginExclusive = yCoords.getIndexedIntervalExclusive(y1 - margin, y2 + margin);
        IndexedInterval yWithMarginInclusive = yCoords.getIndexedInterval(y1 - margin, y2 + margin);

        if (segment.isHorizontal()) {
            routerCells.mark(xWithMarginInclusive, yWithMarginInclusive, CellState.HORIZONTAL_PRIVATE);
            routerCells.mark(xWithMarginExclusive, yWithMarginExclusive, CellState.HORIZONTAL_BLOCK);
            IndexedInterval xInclusiveMin = coordinatesRegistry.getXCoords().getIndexedInterval(x1 - margin, x1);
            routerCells.unmark(xInclusiveMin, yInclusive, CellState.HORIZONTAL_BLOCK);
            IndexedInterval xInclusiveMax = coordinatesRegistry.getXCoords().getIndexedInterval(x2, x2 + margin);
            routerCells.unmark(xInclusiveMax, yInclusive, CellState.HORIZONTAL_BLOCK);
        }

        if (segment.isVertical()) {
            routerCells.mark(xWithMarginInclusive, yWithMarginInclusive, CellState.VERTICAL_PRIVATE);
            routerCells.mark(xWithMarginExclusive, yWithMarginExclusive, CellState.VERTICAL_BLOCK);
            IndexedInterval yInclusiveMin = coordinatesRegistry.getYCoords().getIndexedInterval(y1 - margin, y1);
            routerCells.unmark(xInclusive, yInclusiveMin, CellState.VERTICAL_BLOCK);
            IndexedInterval yInclusiveMax = coordinatesRegistry.getYCoords().getIndexedInterval(y2, y2 + margin);
            routerCells.unmark(xInclusive, yInclusiveMax, CellState.VERTICAL_BLOCK);
        }
        routerCells.markSourcePorts(xInclusive, yInclusive, sourcePort);
    }

    /**
     * Augment route with path information.
     *
     * @param path
     *            the list of indexed points representing the path
     * @return route with path information added
     */
    protected Route augmentRouteSegments(Route route, List<IndexedPoint> path) {
        for (IndexedPoint point: path) {
            route.add(coordinates.getPoint(point.getX(), point.getY()));
        }
        return route;
    }

    /**
     * Remove points not forming route corners or end-points.
     *
     * @param path
     *            list of indexed points forming the route segments
     * @return new list of points without points in the middle of route segments
     */
    protected List<IndexedPoint> getCleanPath(List<IndexedPoint> path) {

        assert path.size() >= 2;

        List<IndexedPoint> cleanPath = new ArrayList<>();

        cleanPath.add(path.get(0));

        for (int i = 1; i < path.size() - 1; i++) {
            if (!isLineFormed(path.get(i - 1), path.get(i), path.get(i + 1))) {
                cleanPath.add(path.get(i));
            }
        }

        cleanPath.add(path.get(path.size() - 1));

        return cleanPath;
    }

    private boolean isLineFormed(IndexedPoint p1, IndexedPoint p2, IndexedPoint p3) {
        assert !p1.equals(p2) && !p2.equals(p3) && !p3.equals(p1);

        if (p1.getX() == p2.getX() && p2.getX() == p3.getX()) {
            return true;
        }

        if (p1.getY() == p2.getY() && p2.getY() == p3.getY()) {
            return true;
        }

        return false;
    }

    /**
     * from the given graph, the tree and its reached point, find the route path.
     *
     * @return list of indexed route coordinates
     */
    protected List<IndexedPoint> buildPath(RouteTree tree, IndexedPoint reachedPoint, IndexedPoint[][] sourceCells) {
        List<IndexedPoint> path = tree.getPathTo(reachedPoint);
        IndexedPoint next = reachedPoint;
        do {
            next = sourceCells[next.getX()][next.getY()];

            if (next != null) {
                path.add(next);
            }
        } while (next != null);

        if (path.size() < 2) {
            return null;
        }

        return path;
    }

    /**
     * Returns the path from the source of the tree to the destination, or null if it is not found.
     */
    protected abstract List<IndexedPoint> findPathOrNull(RouteTree tree, IndexedPoint destination);

}
