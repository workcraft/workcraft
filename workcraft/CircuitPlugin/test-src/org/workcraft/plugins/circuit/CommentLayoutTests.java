package org.workcraft.plugins.circuit;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.workcraft.Framework;
import org.workcraft.dom.math.CommentNode;
import org.workcraft.dom.visual.BoundingBoxHelper;
import org.workcraft.dom.visual.ConnectionHelper;
import org.workcraft.dom.visual.VisualComment;
import org.workcraft.dom.visual.VisualComponent;
import org.workcraft.dom.visual.connections.VisualConnection;
import org.workcraft.exceptions.InvalidConnectionException;
import org.workcraft.plugins.circuit.commands.CircuitLayoutCommand;
import org.workcraft.plugins.circuit.commands.CircuitLayoutRoutingCommand;
import org.workcraft.utils.ModelUtils;

import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.List;

class CommentLayoutTests {

    private final VisualCircuit circuit = new VisualCircuit(new Circuit());

    @BeforeAll
    static void init() {
        Framework.getInstance().init();
    }

    @Test
    void commentStaysWithNearestComponentTest() {
        VisualComponent nearComponent = createComponent(12.0, 6.0);
        createComponent(14.0, 1.0);
        VisualComment comment = createComment("note", 12.5, 4.0);
        new CircuitLayoutCommand().layout(circuit);
        assertOffset(0.5, -2.0, nearComponent, comment);
    }

    @Test
    void nearestComponentIsFoundByBordersTest() {
        createComponent(0.0, 0.0);
        VisualFunctionComponent tallComponent = createComponent(0.0, 12.0);
        for (int i = 0; i < 10; i++) {
            tallComponent.createContact(Contact.IOType.INPUT);
        }
        tallComponent.setContactsDefaultPosition();
        double top = tallComponent.getBoundingBox().getMinY();
        // The centre of the small component is closer, but not its border
        VisualComment comment = createComment("note", 0.0, top - 1.5);
        Assertions.assertTrue(comment.getY() < 12.0 - comment.getY());
        double offset = comment.getY() - tallComponent.getY();
        new CircuitLayoutCommand().layout(circuit);
        assertOffset(0.0, offset, tallComponent, comment);
    }

    @Test
    void commentStaysWithPortTest() {
        VisualContact port = circuit.getOrCreatePort("in", Contact.IOType.INPUT);
        port.setPosition(new Point2D.Double(12.0, 6.0));
        VisualComment comment = createComment("note", 12.5, 4.0);
        new CircuitLayoutCommand().layout(circuit);
        assertOffset(0.5, -2.0, port, comment);
    }

    @Test
    void commentHasSpaceBetweenComponentsTest() {
        VisualComponent upper = createComponent(0.0, 0.0);
        VisualComponent lower = createComponent(0.0, 20.0);
        VisualComment comment = createComment("line 1|line 2|line 3|line 4|line 5|line 6", 0.0, 4.5);
        new CircuitLayoutCommand().layout(circuit);
        assertOffset(0.0, 4.5, upper, comment);
        Assertions.assertFalse(getBounds(comment).intersects(lower.getBoundingBox()));
    }

    @Test
    void namesOfLongWireMoveToDriverPinTest() throws InvalidConnectionException {
        VisualFunctionComponent component = createComponent(0.0, 0.0);
        VisualContact driver = component.getFirstVisualOutput();
        connectWithBend(driver, createComponent(40.0, 20.0), 10.0);
        VisualComment first = createComment("w[0]", 10.5, 9.0);
        VisualComment second = createComment("w[1]", 10.5, 11.0);
        new CircuitLayoutCommand().layout(circuit);
        Rectangle2D firstBounds = getBounds(first);
        Rectangle2D secondBounds = getBounds(second);
        assertNextToPin(firstBounds, driver);
        Assertions.assertEquals(firstBounds.getMinY(), secondBounds.getMinY(), 0.01);
        Assertions.assertTrue(firstBounds.getMaxX() <= secondBounds.getMinX());

        // They keep their place in the next layout
        Point2D offset = getOffset(component, first);
        new CircuitLayoutCommand().layout(circuit);
        Assertions.assertEquals(0.0, offset.distance(getOffset(component, first)), 0.01);
    }

    @Test
    void nameOfLongWireMovesToPortTest() throws InvalidConnectionException {
        VisualContact port = circuit.getOrCreatePort("in", Contact.IOType.INPUT);
        connectWithBend(port, createComponent(40.0, 20.0), 10.0);
        VisualComment comment = createComment("w", 10.5, 10.0);
        new CircuitLayoutCommand().layout(circuit);
        assertNextToPin(getBounds(comment), port);
    }

    @Test
    void nameOfLongWireInPageMovesToDriverPinTest() throws InvalidConnectionException {
        VisualFunctionComponent component = createComponent(0.0, 0.0);
        VisualFunctionComponent drivenComponent = createComponent(40.0, 20.0);
        VisualContact driver = component.getFirstVisualOutput();
        connectWithBend(driver, drivenComponent, 10.0);
        circuit.select(List.of(component, drivenComponent));
        circuit.groupPageSelection().setPosition(new Point2D.Double(100.0, 50.0));
        Point2D position = component.getRootSpacePosition();
        VisualComment comment = createComment("w", position.getX() + 10.5, position.getY() + 10.0);
        new CircuitLayoutCommand().layout(circuit);
        assertNextToPin(getBounds(comment), driver);
    }

    @Test
    void namesOfDifferentWiresMoveToTheirPinsTest() throws InvalidConnectionException {
        VisualContact driver1 = createComponent(0.0, 0.0).getFirstVisualOutput();
        VisualContact driver2 = createComponent(0.0, 30.0).getFirstVisualOutput();
        connectWithBend(driver1, createComponent(40.0, 20.0), 10.0);
        connectWithBend(driver2, createComponent(40.0, 50.0), 10.0);
        VisualComment comment1 = createComment("w1", 10.5, 10.0);
        VisualComment comment2 = createComment("w2", 10.5, 40.0);
        new CircuitLayoutCommand().layout(circuit);
        assertNextToPin(getBounds(comment1), driver1);
        assertNextToPin(getBounds(comment2), driver2);
    }

    @Test
    void nameBetweenWiresMovesToNearestOneTest() throws InvalidConnectionException {
        VisualContact nearDriver = createComponent(0.0, 0.0).getFirstVisualOutput();
        VisualContact farDriver = createComponent(0.0, -5.0).getFirstVisualOutput();
        connectWithBend(nearDriver, createComponent(40.0, 20.0), 10.0);
        connectWithBend(farDriver, createComponent(40.0, 25.0), 10.9);
        VisualComment comment = createComment("w", 10.0, 10.0);
        new CircuitLayoutCommand().layout(circuit);
        assertNextToPin(getBounds(comment), nearDriver);
    }

    private void connectWithBend(VisualContact driver, VisualFunctionComponent component, double x)
            throws InvalidConnectionException {

        VisualContact driven = component.getFirstVisualInput();
        ConnectionHelper.addControlPoints(circuit.connect(driver, driven), List.of(
                new Point2D.Double(x, driver.getRootSpaceY()), new Point2D.Double(x, driven.getRootSpaceY())));
    }

    private static void assertNextToPin(Rectangle2D bounds, VisualContact pin) {
        Assertions.assertEquals(0.25, bounds.getMinX() - pin.getRootSpaceX(), 0.01);
        Assertions.assertEquals(0.25, pin.getRootSpaceY() - bounds.getMaxY(), 0.01);
    }

    private static Point2D getOffset(VisualComponent component, VisualComment comment) {
        return new Point2D.Double(comment.getX() - component.getX(), comment.getY() - component.getY());
    }

    @Test
    void distantCommentsStayAboveAndBelowTest() throws InvalidConnectionException {
        VisualFunctionComponent component = createComponent(0.0, 0.0);
        circuit.connect(component.getFirstVisualOutput(), createComponent(20.0, 0.0).getFirstVisualInput());
        VisualComment note = createComment("note", 0.0, 3.0);
        VisualComment footer = createComment("footer", 9.0, 30.0);
        VisualComment bottom = createComment("bottom", 3.0, 20.0);
        VisualComment subtitle = createComment("subtitle", -30.0, -20.0);
        VisualComment title = createComment("title", 30.0, -40.0);
        new CircuitLayoutCommand().layout(circuit);
        Assertions.assertTrue(getBounds(title).getMaxY() < getBounds(subtitle).getMinY());
        Assertions.assertTrue(getBounds(bottom).getMaxY() < getBounds(footer).getMinY());
        Assertions.assertEquals(getBounds(title).getCenterX(), getBounds(footer).getCenterX(), 0.01);
        // They are too far to be attached to a component by the next layout
        Assertions.assertTrue(component.getBoundingBox().getMinY() - getBounds(subtitle).getMaxY() > 3.0);
        Assertions.assertTrue(getBounds(bottom).getMinY() - getBounds(note).getMaxY() > 3.0);
    }

    @Test
    void namesAlongWireKeepOrderTest() throws InvalidConnectionException {
        VisualContact driver = createComponent(0.0, 0.0).getFirstVisualOutput();
        circuit.connect(driver, createComponent(40.0, 0.0).getFirstVisualInput());
        VisualComment second = createComment("w[1]", 25.0, driver.getRootSpaceY());
        VisualComment first = createComment("w[0]", 15.0, driver.getRootSpaceY());
        new CircuitLayoutCommand().layout(circuit);
        Assertions.assertTrue(first.getX() < second.getX());
    }

    @Test
    void commentsWithoutComponentsAreNotMovedTest() {
        VisualComment comment = createComment("note", 3.0, 7.0);
        new CircuitLayoutCommand().layout(circuit);
        Assertions.assertEquals(new Point2D.Double(3.0, 7.0), comment.getPosition());
    }

    @Test
    void wireAvoidsNoteTest() throws InvalidConnectionException {
        Assertions.assertFalse(isWireThroughComment("note", 10.0));
    }

    @Test
    void wireAvoidsNoteOfTwoLinesInFrontOfPinTest() throws InvalidConnectionException {
        Assertions.assertFalse(isWireThroughComment("line 1|line 2", 3.5));
    }

    @Test
    void wireGoesThroughItsNameTest() throws InvalidConnectionException {
        Assertions.assertTrue(isWireThroughComment("w[0]", 3.5));
    }

    private boolean isWireThroughComment(String label, double x) throws InvalidConnectionException {
        VisualContact driver = createComponent(0.0, 0.0).getFirstVisualOutput();
        VisualFunctionComponent drivenComponent = createComponent(20.0, 0.0);
        VisualConnection connection = circuit.connect(driver, drivenComponent.getFirstVisualInput());
        VisualComment comment = createComment(label, x, driver.getRootSpaceY());
        new CircuitLayoutRoutingCommand().layout(circuit);
        Point2D previous = driver.getRootSpacePosition();
        for (Point2D point : ConnectionHelper.getControlPoints(connection)) {
            if (getBounds(comment).intersectsLine(previous.getX(), previous.getY(), point.getX(), point.getY())) {
                return true;
            }
            previous = point;
        }
        Point2D last = drivenComponent.getFirstVisualInput().getRootSpacePosition();
        return getBounds(comment).intersectsLine(previous.getX(), previous.getY(), last.getX(), last.getY());
    }

    private VisualFunctionComponent createComponent(double x, double y) {
        VisualFunctionComponent component = circuit.createFunctionComponent(null);
        component.createContact(Contact.IOType.INPUT);
        component.createContact(Contact.IOType.OUTPUT);
        component.setContactsDefaultPosition();
        component.setPosition(new Point2D.Double(x, y));
        return component;
    }

    private VisualComment createComment(String label, double x, double y) {
        VisualComment comment = circuit.createVisualComponent(new CommentNode(), VisualComment.class);
        comment.setLabel(label);
        comment.setPosition(new Point2D.Double(x, y));
        return comment;
    }

    private Rectangle2D getBounds(VisualComment comment) {
        ModelUtils.refreshBoundingBox(circuit, comment);
        return BoundingBoxHelper.move(comment.getBoundingBoxInLocalSpace(), comment.getRootSpacePosition());
    }

    private static void assertOffset(double x, double y, VisualComponent component, VisualComment comment) {
        Assertions.assertEquals(x, comment.getX() - component.getX(), 0.01);
        Assertions.assertEquals(y, comment.getY() - component.getY(), 0.01);
    }

}
