package org.workcraft.plugins.circuit.routing.impl;

import org.workcraft.plugins.circuit.routing.basic.IndexedPoint;

import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;

/**
 * The routes already found for a net. Its next route can branch off at any of their points.
 */
public class RouteTree {

    private final Map<IndexedPoint, IndexedPoint> pointToPrevious = new HashMap<>();

    private int minX;
    private int maxX;
    private int minY;
    private int maxY;

    public RouteTree(IndexedPoint source) {
        pointToPrevious.put(source, null);
        minX = source.getX();
        maxX = source.getX();
        minY = source.getY();
        maxY = source.getY();
    }

    public boolean contains(int x, int y) {
        // Most points are outside the area of the tree, and the map is slow
        return (getNearestX(x) == x) && (getNearestY(y) == y) && pointToPrevious.containsKey(IndexedPoint.create(x, y));
    }

    public boolean hasRoutes() {
        return pointToPrevious.size() > 1;
    }

    /**
     * Adds a path from the source, including all points in the middle of its segments.
     */
    public void addPath(List<IndexedPoint> path) {
        for (int i = 1; i < path.size(); i++) {
            IndexedPoint point = path.get(i);
            pointToPrevious.putIfAbsent(point, path.get(i - 1));
            minX = Math.min(minX, point.getX());
            maxX = Math.max(maxX, point.getX());
            minY = Math.min(minY, point.getY());
            maxY = Math.max(maxY, point.getY());
        }
    }

    /**
     * Returns the path from the source to the given point of the tree.
     */
    public List<IndexedPoint> getPathTo(IndexedPoint point) {
        LinkedList<IndexedPoint> path = new LinkedList<>();
        for (IndexedPoint next = point; next != null; next = pointToPrevious.get(next)) {
            path.addFirst(next);
        }
        return path;
    }

    public int getNearestX(int x) {
        return Math.clamp(x, minX, maxX);
    }

    public int getNearestY(int y) {
        return Math.clamp(y, minY, maxY);
    }

}
