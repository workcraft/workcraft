package org.workcraft.plugins.circuit.routing.impl;

import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * Main router class.
 */
public class Router {

    private final AbstractRoutingAlgorithm algorithm = new DijkstraRouter();
    private RouterTask routerTask = null;
    private List<Route> routesFound = null;
    private CoordinatesRegistry coordinates = null;

    /**
     * Routes the connections, checking for cancellation before each of them.
     *
     * @return false if cancelled, there is no routing result then
     */
    public boolean routeConnections(RouterTask routerTask, BooleanSupplier cancelRequested) {
        if (routerTask == null || routerTask.equals(this.routerTask)) {
            return true;
        }
        this.routerTask = routerTask;
        coordinates = new CoordinatesRegistryBuilder().buildCoordinates(routerTask);
        coordinates.setRouterCells(RouterCellsBuilder.buildRouterCells(coordinates, routerTask));
        routesFound = algorithm.routeOrNull(routerTask, coordinates, cancelRequested);
        return routesFound != null;
    }

    public RouterTask getObstacles() {
        return routerTask;
    }

    public CoordinatesRegistry getCoordinatesRegistry() {
        return coordinates;
    }

    public List<Route> getRoutingResult() {
        return routesFound;
    }

}
