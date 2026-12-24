package org.workcraft.plugins.circuit.routing.impl;

import org.workcraft.plugins.circuit.CircuitLayoutSettings;
import org.workcraft.plugins.circuit.routing.basic.Rectangle;
import org.workcraft.plugins.circuit.routing.basic.RouterPort;

import java.util.DoubleSummaryStatistics;

/**
 * Service object building {@link CoordinatesRegistry} for the router.
 */
public class CoordinatesRegistryBuilder {

    /** Space for wires around the pins and components, less than the space placed between ports and components. */
    private static final double BORDER = 2.0;

    public CoordinatesRegistry buildCoordinates(RouterTask routerTask) {
        CoordinatesRegistry registry = new CoordinatesRegistry();
        registerTracks(registry, routerTask);
        routerTask.getPorts().forEach(registry::registerPort);
        registerObstacleCoordinates(registry, routerTask);
        return registry;
    }

    private void registerTracks(CoordinatesRegistry registry, RouterTask routerTask) {
        DoubleSummaryStatistics xStatistics = new DoubleSummaryStatistics();
        DoubleSummaryStatistics yStatistics = new DoubleSummaryStatistics();
        for (Rectangle rectangle : routerTask.getRectangles()) {
            yStatistics.accept(rectangle.getY() - BORDER);
            yStatistics.accept(rectangle.getY() + rectangle.getHeight() + BORDER);
        }
        for (RouterPort port : routerTask.getPorts()) {
            // Wires can go round the pin on its open side only, so not behind the ports of the circuit
            xStatistics.accept(port.getLocation().getX());
            xStatistics.accept(port.getLocation().getX() + BORDER * port.getDirection().getDx());
            yStatistics.accept(port.getLocation().getY() - BORDER);
            yStatistics.accept(port.getLocation().getY() + BORDER);
        }
        registerTracks(registry.getXCoords(), xStatistics.getMin(), xStatistics.getMax());
        registerTracks(registry.getYCoords(), yStatistics.getMin(), yStatistics.getMax());
    }

    private void registerTracks(IndexedCoordinates coordinates, double from, double to) {
        double step = CircuitLayoutSettings.getSnappingMinor();
        for (double value = step * Math.ceil(from / step); value <= to; value += step) {
            coordinates.addPublic(value);
        }
    }

    private void registerObstacleCoordinates(CoordinatesRegistry registry, RouterTask routerTask) {
        for (Rectangle rec: routerTask.getRectangles()) {
            IndexedCoordinates xCoords = registry.getXCoords();
            boolean foundHorizontal = xCoords.isIntervalOccupied(rec.getX(), rec.getX() + rec.getWidth());
            if (!foundHorizontal) {
                xCoords.addPrivate(rec.getX() + rec.getWidth() / 2);
            }

            IndexedCoordinates yCoords = registry.getYCoords();
            boolean foundVertical = yCoords.isIntervalOccupied(rec.getY(), rec.getY() + rec.getHeight());
            if (!foundVertical) {
                yCoords.addPrivate(rec.getY() + rec.getHeight() / 2);
            }
        }
    }

}
