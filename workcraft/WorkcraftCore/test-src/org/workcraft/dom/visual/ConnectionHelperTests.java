package org.workcraft.dom.visual;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.workcraft.dom.visual.connections.VisualConnection;

import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.List;

class ConnectionHelperTests {

    private static final Point2D FIRST_POSITION = new Point2D.Double(20.0, 0.0);
    private static final Point2D SECOND_POSITION = new Point2D.Double(30.0, 0.0);

    // Without the position of the group these are the positions of the connected nodes
    private static final List<Point2D> CORNERS = List.of(new Point2D.Double(0.0, 0.0), new Point2D.Double(10.0, 0.0));

    private VisualConnection connection;

    @BeforeEach
    void createConnectionInGroup() {
        VisualGroup root = new VisualGroup();
        VisualGroup group = new VisualGroup();
        root.add(group);
        SquareNode first = new SquareNode(new Rectangle2D.Double(-1.0, -1.0, 2.0, 2.0));
        SquareNode second = new SquareNode(new Rectangle2D.Double(-1.0, -1.0, 2.0, 2.0));
        connection = new VisualConnection(null, first, second);
        group.add(first);
        group.add(second);
        group.add(connection);
        group.setPosition(new Point2D.Double(20.0, 0.0));
        second.setPosition(new Point2D.Double(10.0, 0.0));
    }

    @Test
    void addedCornersInGroupAreKeptTest() {
        ConnectionHelper.addControlPoints(connection, CORNERS);
        Assertions.assertEquals(CORNERS, ConnectionHelper.getControlPoints(connection));
    }

    @Test
    void prependedCornersInGroupAreKeptTest() {
        ConnectionHelper.prependControlPoints(connection, CORNERS);
        Assertions.assertEquals(CORNERS, ConnectionHelper.getControlPoints(connection));
    }

    @Test
    void cornersAtConnectedNodesInGroupAreSkippedTest() {
        ConnectionHelper.addControlPoints(connection, List.of(FIRST_POSITION, SECOND_POSITION));
        ConnectionHelper.prependControlPoints(connection, List.of(FIRST_POSITION, SECOND_POSITION));
        Assertions.assertEquals(List.of(), ConnectionHelper.getControlPoints(connection));
    }

    @Test
    void cornerAfterMergedNodeIsKeptTest() {
        SquareNode node = new SquareNode(new Rectangle2D.Double(-1.0, -1.0, 2.0, 2.0));
        VisualConnection nextConnection = new VisualConnection(null, connection.getSecond(), node);
        ((VisualGroup) connection.getParent()).add(List.of(node, nextConnection));
        node.setPosition(new Point2D.Double(20.0, 10.0));
        List<Point2D> corner = List.of(new Point2D.Double(40.0, 0.0));
        ConnectionHelper.addControlPoints(nextConnection, corner);
        // The merged node is on the straight way to the corner
        Assertions.assertEquals(corner, ConnectionHelper.getMergedControlPoints(
                (SquareNode) connection.getSecond(), connection, nextConnection));
    }

}
