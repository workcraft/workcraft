package org.workcraft.plugins.circuit.routing;

import org.junit.jupiter.api.Test;
import org.workcraft.plugins.circuit.routing.basic.Point;
import org.workcraft.plugins.circuit.routing.basic.PortDirection;
import org.workcraft.plugins.circuit.routing.basic.Rectangle;
import org.workcraft.plugins.circuit.routing.basic.RouterConnection;
import org.workcraft.plugins.circuit.routing.basic.RouterPort;
import org.workcraft.plugins.circuit.routing.impl.Route;
import org.workcraft.plugins.circuit.routing.impl.Router;
import org.workcraft.plugins.circuit.routing.impl.RouterTask;

import java.awt.geom.Line2D;
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.DoubleStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RouterTests {

    private final RouterTask task = new RouterTask();
    private final RouterPort source = new RouterPort(PortDirection.EAST, new Point(0.0, 0.0));
    private final RouterPort destination = new RouterPort(PortDirection.WEST, new Point(10.0, 0.0));

    @Test
    void wireGoesRoundLongObstacleTest() {
        double halfHeight = 40.0;
        task.addRectangle(new Rectangle(4.0, -halfHeight, 2.0, 2.0 * halfHeight));
        Route route = routeConnection();
        assertTrue(route.isRouteFound());
        assertTrue(route.getPoints().stream().anyMatch(point -> Math.abs(point.getY()) > halfHeight));
    }

    @Test
    void wireGoesRoundShorterSideOfObstacleTest() {
        // Both ends are farther from the pins than the border around them
        for (double top : new double[]{-4.0, -10.0}) {
            RouterTask obstacleTask = new RouterTask();
            obstacleTask.addRectangle(new Rectangle(4.0, top, 2.0, 14.0));
            obstacleTask.addConnection(new RouterConnection(source, destination));
            boolean isAbove = top == -4.0;
            assertTrue(route(obstacleTask).get(0).getPoints().stream()
                    .anyMatch(point -> isAbove ? (point.getY() < -4.0) : (point.getY() > 4.0)));
        }
    }

    @Test
    void wireToPinHiddenByOtherPinIsNotRoutedTest() {
        task.addRectangle(new Rectangle(4.0, -1.0, 2.0, 2.0));
        task.addPort(source);
        task.addPort(new RouterPort(PortDirection.EAST, source.getLocation()));
        assertFalse(routeConnection().isRouteFound());
    }

    @Test
    void wireBranchesOffNearItsDestinationTest() {
        task.addRectangle(new Rectangle(20.0, 8.0, 2.0, 2.0));
        task.addConnection(new RouterConnection(source, new RouterPort(PortDirection.WEST, new Point(30.0, 5.0))));
        task.addConnection(new RouterConnection(source, new RouterPort(PortDirection.WEST, new Point(30.0, 12.0))));
        List<Route> routes = route();
        List<Point> points = routes.get(1).getPoints();
        // The first wire is used until the other one turns to its destination
        assertTrue(points.get(points.size() - 2).getX() > 22.0);
        assertTrue(routes.get(0).getPoints().containsAll(points.subList(0, points.size() - 3)));
    }

    @Test
    void wiresFromPinNextToDrivenPinAreRoutedTest() {
        RouterPort pin = new RouterPort(PortDirection.EAST, new Point(0.0, 0.0));
        task.addRectangle(new Rectangle(-2.0, -1.0, 1.0, 2.0));
        task.addConnection(new RouterConnection(pin, new RouterPort(PortDirection.WEST, new Point(0.25, 0.4))));
        task.addConnection(new RouterConnection(pin, destination));
        assertTrue(route().stream().allMatch(Route::isRouteFound));
    }

    @Test
    void wireBetweenPinsAtSamePointIsNotRoutedTest() {
        task.addRectangle(new Rectangle(4.0, -1.0, 2.0, 2.0));
        task.addConnection(new RouterConnection(source, new RouterPort(PortDirection.WEST, source.getLocation())));
        assertFalse(route().get(0).isRouteFound());
    }

    @Test
    void wireGoesRoundOtherWireTest() {
        addWire(2.0, 5.0, 1.0, 1.0);
        addWire(3.0, 6.0, 3.0, 4.0);
        assertEquals(0, countCrossings(route()));
    }

    @Test
    void numberOfTracksDoesNotMakeWayLongerTest() {
        // The way round the other wire is short, but there are many tracks to cross
        addWire(0.0, 5.0, 7.0, 3.0);
        addWire(5.0, 2.0, 7.0, 4.0);
        assertEquals(0, countCrossings(route()));
    }

    @Test
    void firstWireAvoidsCrossingLaterOneTest() {
        addWire(0.0, 2.0, 6.0, 14.0);
        addWire(8.0, 8.0, 2.0, 0.0);
        assertEquals(0, countCrossings(route()));
    }

    @Test
    void wireAvoidsCrossingMovedOneTest() {
        // One of the wires can avoid crossing only after another one is routed again
        addWire(5.0, 8.0, 0.0, 2.0);
        addWire(6.0, 1.0, 1.0, 3.0);
        addWire(0.0, 8.0, 3.0, 1.0);
        assertEquals(0, countCrossings(route()));
    }

    @Test
    void wiresCrossingTwiceMoveTogetherTest() {
        // None of the wires can avoid the other one while it is in place
        addWire(1.0, 1.0, 1.25, 0.0);
        addWire(0.0, 0.25, 1.75, 0.5);
        assertEquals(0, countCrossings(route()));
    }

    @Test
    void wiresMovedTogetherAvoidEachOtherTest() {
        addWire(1.0, 1.5, 0.5, 1.0);
        addWire(0.25, 0.25, 1.75, 1.25);
        addWire(1.0, 0.0, 0.5, 1.5);
        addWire(1.0, 1.75, 0.75, 0.25);
        assertEquals(0, countCrossings(route()));
    }

    @Test
    void pinsAtNearlySamePositionShareTrackTest() {
        addWire(0.7575, 1.5075, 1.5, 0.5);
        addWire(0.5, 1.75, 0.5, 0.75);
        assertEquals(0, countCrossings(route()));
    }

    @Test
    void wiresUseAllSpaceBetweenPinsTest() {
        for (int i = 0; i < 3; i++) {
            addWire(0.0, i, 4.0, i + 6.0);
        }
        assertEquals(0, countCrossings(route()));
    }

    @Test
    void wiresMovedTogetherUseBetterOrderTest() {
        addWire(0.75, 1.0, 1.75, 0.0);
        addWire(0.75, 1.75, 1.0, 0.5);
        addWire(0.25, 1.25, 0.75, 1.25);
        addWire(1.25, 0.5, 1.25, 0.75);
        addWire(0.0, 0.0, 1.25, 1.25);
        // The other order leaves one more
        assertEquals(4, countCrossings(route()));
    }

    @Test
    void crossingsOfRoutesTest() {
        Route bentRoute = createRoute(new Point(0.0, 0.0), new Point(4.0, 0.0), new Point(4.0, 4.0));
        Route crossingRoute = createRoute(new Point(2.0, -2.0), new Point(2.0, 2.0), new Point(6.0, 2.0));
        Set<Point> crossings = Set.of(new Point(2.0, 0.0), new Point(4.0, 2.0));
        assertEquals(crossings, bentRoute.getCrossings(crossingRoute));
        assertEquals(crossings, crossingRoute.getCrossings(bentRoute));
        Route touchingRoute = createRoute(new Point(0.0, -2.0), new Point(0.0, 2.0), new Point(4.0, 2.0));
        assertEquals(Set.of(), bentRoute.getCrossings(touchingRoute));
        Route touchingEndRoute = createRoute(new Point(2.0, 0.0), new Point(2.0, 2.0));
        assertEquals(Set.of(), bentRoute.getCrossings(touchingEndRoute));
    }

    private Route createRoute(Point... points) {
        Route route = new Route(source, destination);
        List.of(points).forEach(route::add);
        return route;
    }

    @Test
    void wiresMovedTogetherKeepRoutesTest() {
        // The order of wires that is cheap for those it routes leaves another one without a way
        addWire(0.0, 0.5, 0.5, 1.0);
        addWire(0.5, 1.25, 0.5, 0.5);
        addWire(1.25, 1.75, 1.25, 0.25);
        addWire(0.25, 1.25, 0.5, 0.75);
        addWire(1.5, 0.0, 0.75, 0.5);
        assertTrue(route().stream().allMatch(Route::isRouteFound));
    }

    @Test
    void shortWireDoesNotBendLongOneTest() {
        // The shorter wire is routed first, but the other one must decide the common way
        RouterPort farPin = new RouterPort(PortDirection.WEST, new Point(8.0, 5.0));
        RouterPort pin = new RouterPort(PortDirection.EAST, new Point(0.0, 5.0));
        task.addConnection(new RouterConnection(pin, new RouterPort(PortDirection.WEST, new Point(6.0, 6.0))));
        task.addConnection(new RouterConnection(pin, farPin));
        Route farRoute = route().stream()
                .filter(route -> route.destination.equals(farPin))
                .findFirst().orElseThrow();

        assertEquals(List.of(pin.getLocation(), farPin.getLocation()), farRoute.getPoints());
    }

    @Test
    void wiresGoingDownUseFreeSpaceTest() {
        addWire(0.0, 0.0, 20.0, 8.0);
        addWire(0.0, 1.0, 20.0, 9.0);
        addWire(0.0, 2.0, 20.0, 10.0);
        assertWiresAreApart(3, new Line2D.Double(0.1, 5.0, 19.9, 5.0));
    }

    @Test
    void wiresGoingUpUseFreeSpaceTest() {
        addWire(0.0, 8.0, 20.0, 0.0);
        addWire(0.0, 9.0, 20.0, 1.0);
        addWire(0.0, 10.0, 20.0, 2.0);
        assertWiresAreApart(3, new Line2D.Double(0.1, 5.0, 19.9, 5.0));
    }

    @Test
    void horizontalWiresUseFreeSpaceTest() {
        for (int i = 0; i < 3; i++) {
            task.addConnection(new RouterConnection(new RouterPort(PortDirection.SOUTH, new Point(i, 0.0)),
                    new RouterPort(PortDirection.NORTH, new Point(i + 8.0, 20.0))));
        }
        assertWiresAreApart(3, new Line2D.Double(5.0, -10.0, 5.0, 30.0));
    }

    private void assertWiresAreApart(int count, Line2D cut) {
        List<Point2D> points = route().stream()
                .flatMap(route -> getSegments(route).stream())
                .filter(segment -> segment.intersectsLine(cut))
                .<Point2D>map(segment -> (cut.getY1() == cut.getY2())
                        ? new Point2D.Double(segment.getX1(), cut.getY1())
                        : new Point2D.Double(cut.getX1(), segment.getY1()))
                .toList();

        assertEquals(count, points.size());
        for (Point2D point : points) {
            assertTrue(points.stream().allMatch(other -> (other == point) || (other.distance(point) >= 1.0)));
        }
    }

    @Test
    void wireThatIsNotRoutedDoesNotBlockOthersTest() {
        task.addPort(source);
        task.addPort(new RouterPort(PortDirection.EAST, source.getLocation()));
        task.addConnection(new RouterConnection(source, destination));
        addWire(2.0, 0.0, 8.0, 0.0);
        assertEquals(2, getRouteFrom(new Point(2.0, 0.0)).getPoints().size());
    }

    @Test
    void wireDoesNotGoBehindPortsTest() {
        for (int i = -1; i <= 1; i++) {
            addWire(0.0, i, 20.0, i);
        }
        // Going behind the ports would not cross their wires
        RouterPort pin = new RouterPort(PortDirection.WEST, new Point(6.0, -3.0));
        task.addConnection(new RouterConnection(pin, new RouterPort(PortDirection.WEST, new Point(6.0, 3.0))));
        assertTrue(getRouteFrom(pin.getLocation()).getPoints().stream().allMatch(point -> point.getX() > 0.0));
    }

    @Test
    void wireLeavesSpaceForNameOfComponentTest() {
        // The straight way of the wire goes just below the component
        Rectangle component = new Rectangle(4.0, -2.2, 2.0, 2.0);
        task.addRectangle(component);
        double bottom = component.getY() + component.getHeight();
        Line2D nameLine = new Line2D.Double(4.0, bottom, 6.0, bottom);
        assertTrue(getSegments(routeConnection()).stream()
                .flatMapToDouble(segment -> DoubleStream.of(nameLine.ptSegDist(segment.getP1()),
                        segment.ptSegDist(nameLine.getP1()), segment.ptSegDist(nameLine.getP2())))
                .allMatch(distance -> distance >= 0.5));
    }

    @Test
    void wireFollowsDirectionOfPinsTest() {
        for (PortDirection sourceDirection : PortDirection.values()) {
            for (PortDirection destinationDirection : PortDirection.values()) {
                RouterTask pairTask = new RouterTask();
                RouterPort from = new RouterPort(sourceDirection, new Point(0.0, 0.0));
                RouterPort to = new RouterPort(destinationDirection, new Point(10.0, 7.0));
                pairTask.addConnection(new RouterConnection(from, to));
                List<Point> points = route(pairTask).get(0).getPoints();
                assertFollowsDirection(from, points.get(0), points.get(1));
                assertFollowsDirection(to, points.get(points.size() - 1), points.get(points.size() - 2));
            }
        }
    }

    @Test
    void wireDoesNotCrossNextToPinTest() {
        // The straight way of the first wire goes just in front of this pin
        RouterPort pin = new RouterPort(PortDirection.NORTH, new Point(10.0, 5.25));
        addWire(0.0, 5.0, 20.0, 5.0);
        task.addConnection(new RouterConnection(pin, new RouterPort(PortDirection.WEST, new Point(20.0, 0.0))));
        Route wire = getRouteFrom(new Point(0.0, 5.0));
        assertTrue(getSegments(wire).stream().allMatch(segment -> segment.ptSegDist(10.0, 5.25) >= 0.5));
    }

    @Test
    void wireDoesNotTakeFirstStepOfOtherPinTest() {
        RouterPort pin = new RouterPort(PortDirection.EAST, new Point(0.0, 0.0));
        task.addPort(pin);
        task.addConnection(new RouterConnection(pin, new RouterPort(PortDirection.WEST, new Point(20.0, 5.0))));
        // The shortest way of this wire turns just in front of the other pin
        RouterPort otherPin = new RouterPort(PortDirection.SOUTH, new Point(0.4, -5.0));
        task.addConnection(new RouterConnection(otherPin, new RouterPort(PortDirection.WEST, new Point(10.0, 0.0))));
        List<Point> points = getRouteFrom(pin.getLocation()).getPoints();
        assertFollowsDirection(pin, points.get(0), points.get(1));
    }

    private Route getRouteFrom(Point location) {
        return route().stream()
                .filter(route -> route.getPoints().get(0).equals(location))
                .findFirst().orElseThrow();
    }

    private static void assertFollowsDirection(RouterPort pin, Point pinPoint, Point nextPoint) {
        double dx = nextPoint.getX() - pinPoint.getX();
        double dy = nextPoint.getY() - pinPoint.getY();
        assertEquals(pin.getLocation(), pinPoint);
        assertTrue(dx * pin.getDirection().getDx() + dy * pin.getDirection().getDy() >= 0.5,
                () -> pin + " to " + nextPoint);
    }

    private void addWire(double x1, double y1, double x2, double y2) {
        task.addConnection(new RouterConnection(new RouterPort(PortDirection.EAST, new Point(x1, y1)),
                new RouterPort(PortDirection.WEST, new Point(x2, y2))));
    }

    private static int countCrossings(List<Route> routes) {
        int result = 0;
        for (Route first : routes) {
            assertTrue(first.isRouteFound());
            for (Route second : routes.subList(0, routes.indexOf(first))) {
                for (Line2D segment : getSegments(first)) {
                    result += (int) getSegments(second).stream().filter(segment::intersectsLine).count();
                }
            }
        }
        return result;
    }

    private static List<Line2D> getSegments(Route route) {
        List<Line2D> result = new ArrayList<>();
        for (int i = 1; i < route.getPoints().size(); i++) {
            Point from = route.getPoints().get(i - 1);
            Point to = route.getPoints().get(i);
            result.add(new Line2D.Double(from.getX(), from.getY(), to.getX(), to.getY()));
        }
        return result;
    }

    // The order of ports decides which of the close coordinates is kept, so it must not depend on hash codes
    @Test
    void portsKeepOrderTest() {
        List<RouterPort> ports = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            ports.add(new RouterPort(PortDirection.EAST, new Point(i, -i)));
        }
        ports.forEach(task::addPort);
        assertEquals(ports, new ArrayList<>(task.getPorts()));
    }

    private Route routeConnection() {
        task.addConnection(new RouterConnection(source, destination));
        return route().get(0);
    }

    private List<Route> route() {
        return route(task);
    }

    private static List<Route> route(RouterTask task) {
        Router router = new Router();
        assertTrue(router.routeConnections(task, () -> false));
        return router.getRoutingResult();
    }

}
