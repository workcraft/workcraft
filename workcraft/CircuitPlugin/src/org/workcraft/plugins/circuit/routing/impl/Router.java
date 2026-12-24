package org.workcraft.plugins.circuit.routing.impl;

import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * Main router class.
 */
public class Router {

    private final CoordinatesRegistryBuilder registryBuilder = new CoordinatesRegistryBuilder();
    private final AbstractRoutingAlgorithm algorithm = new DijkstraRouter();
    private RouterTask routerTask = null;
    private List<Route> routesFound = null;
    private CoordinatesRegistry coordPhase = null;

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
        routeConnectionsPhase1(cancelRequested);
        if (routesFound != null) {
            routeConnectionsPhase2(cancelRequested);
        }
        return routesFound != null;
    }

    private void routeConnectionsPhase1(BooleanSupplier cancelRequested) {
        coordPhase = registryBuilder.buildPhase1Coordinates(routerTask);
        RouterCells routerCells = RouterCellsBuilder.buildRouterCells(coordPhase, routerTask);
        coordPhase.setRouterCells(routerCells);
        routesFound = algorithm.routeOrNull(routerTask, coordPhase, false, cancelRequested);
    }

    private void routeConnectionsPhase2(BooleanSupplier cancelRequested) {
        UsageCounter usageCounter = algorithm.getUsageCounter();
        coordPhase = registryBuilder.buildPhase2Coordinates(routerTask, coordPhase, usageCounter);
        RouterCells routerCells = RouterCellsBuilder.buildRouterCells(coordPhase, routerTask);
        coordPhase.setRouterCells(routerCells);
        routesFound = algorithm.routeOrNull(routerTask, coordPhase, true, cancelRequested);
    }

    public RouterTask getObstacles() {
        return routerTask;
    }

    public CoordinatesRegistry getCoordinatesRegistry() {
        return coordPhase;
    }

    public List<Route> getRoutingResult() {
        return routesFound;
    }

}
