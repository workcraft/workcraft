package org.workcraft.plugins.circuit.routing.impl;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.workcraft.plugins.circuit.routing.basic.Line;
import org.workcraft.plugins.circuit.routing.basic.Point;
import org.workcraft.plugins.circuit.routing.basic.RouterPort;

public class Route {
    public boolean found;
    public final RouterPort source;
    public final RouterPort destination;
    private final List<Point> points = new ArrayList<>();

    public Route(RouterPort source, RouterPort destination) {
        this.source = source;
        this.destination = destination;
    }

    public void clear() {
        points.clear();
    }

    public void add(Point point) {
        points.add(point);
    }

    public void setRouteFound(boolean isFound) {
        found = isFound;
    }

    public boolean isRouteFound() {
        return found;
    }

    public List<Point> getPoints() {
        return points;
    }

    /**
     * Returns the points where the routes cross, but not those where they only touch.
     */
    public Set<Point> getCrossings(Route other) {
        Set<Point> result = new HashSet<>();
        for (Line segment : getSegments()) {
            for (Line otherSegment : other.getSegments()) {
                if (segment.isHorizontal() && otherSegment.isVertical()) {
                    addCrossing(segment, otherSegment, result);
                }
                if (segment.isVertical() && otherSegment.isHorizontal()) {
                    addCrossing(otherSegment, segment, result);
                }
            }
        }
        return result;
    }

    private static void addCrossing(Line horizontal, Line vertical, Set<Point> crossings) {
        double x = vertical.getX1();
        double y = horizontal.getY1();
        if ((x > horizontal.getMinX()) && (x < horizontal.getMaxX())
                && (y > vertical.getMinY()) && (y < vertical.getMaxY())) {

            crossings.add(new Point(x, y));
        }
    }

    private List<Line> getSegments() {
        List<Line> result = new ArrayList<>();
        for (int i = 1; i < points.size(); i++) {
            Point from = points.get(i - 1);
            Point to = points.get(i);
            result.add(new Line(from.getX(), from.getY(), to.getX(), to.getY()));
        }
        return result;
    }

    @Override
    public String toString() {
        return "Route [points=" + points + "]";
    }

}
