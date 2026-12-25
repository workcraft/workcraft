package org.workcraft.plugins.circuit;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.workcraft.Framework;
import org.workcraft.dom.visual.VisualTransformableNode;
import org.workcraft.formula.jj.ParseException;
import org.workcraft.plugins.circuit.VisualContact.Direction;
import org.workcraft.plugins.circuit.renderers.ComponentRenderingResult.RenderType;
import org.workcraft.plugins.circuit.utils.CircuitUtils;

import java.awt.geom.Point2D;
import java.util.List;
import java.util.function.Consumer;

class PinRotationTests {

    private final VisualCircuit circuit = new VisualCircuit(new Circuit());

    @BeforeAll
    static void init() {
        Framework.getInstance().init();
    }

    @Test
    void pinsOfGateRotatedClockwiseTest() throws ParseException {
        checkGate("a * b + c + d", VisualTransformableNode::rotateClockwise, Direction.SOUTH);
    }

    @Test
    void pinsOfGateRotatedCounterclockwiseTest() throws ParseException {
        checkGate("a * b + c + d", VisualTransformableNode::rotateCounterclockwise, Direction.NORTH);
    }

    @Test
    void pinsOfGateFlippedHorizontallyTest() throws ParseException {
        checkGate("a * b + c", VisualTransformableNode::flipHorizontal, Direction.WEST);
    }

    @Test
    void pinsOfVerticalGateFlippedVerticallyTest() throws ParseException {
        checkGate("a * b + c", gate -> {
            gate.rotateClockwise();
            gate.flipVertical();
        }, Direction.NORTH);
    }

    @Test
    void inputsAreOppositeToOutputDirectionTest() throws ParseException {
        checkGate("a * b + c + d", gate -> gate.getGateOutput().setDirection(Direction.SOUTH), Direction.SOUTH);
    }

    private void checkGate(String function, Consumer<VisualFunctionComponent> transformation, Direction outputDirection)
            throws ParseException {

        VisualFunctionComponent gate = createGate(function);
        transformation.accept(gate);
        Assertions.assertEquals(outputDirection, gate.getGateOutput().getDirection());
        for (VisualContact input : gate.getVisualInputs()) {
            Assertions.assertEquals(outputDirection.flip(), input.getDirection());
        }
    }

    private VisualFunctionComponent createGate(String function) throws ParseException {
        VisualFunctionComponent gate = circuit.createFunctionComponent(null);
        VisualFunctionContact output = gate.createContact(Contact.IOType.OUTPUT);
        output.setSetFunction(CircuitUtils.parsePinFunction(circuit, gate, function));
        Assertions.assertNotNull(gate.getRenderingResult());
        return gate;
    }

    @Test
    void singlePinOfGateIsNotMovedTest() throws ParseException {
        VisualContact input = createGate("a * b + c").getFirstVisualInput();
        Point2D position = input.getPosition();
        input.rotateClockwise();
        Assertions.assertEquals(position, input.getPosition());
        input.rotateCounterclockwise();
        Assertions.assertEquals(position, input.getPosition());
        input.flipHorizontal();
        Assertions.assertEquals(position, input.getPosition());
        input.flipVertical();
        Assertions.assertEquals(position, input.getPosition());
    }

    @Test
    void pinsOfBoxRotatedClockwiseTest() {
        checkBox(VisualTransformableNode::rotateClockwise,
                List.of(Direction.EAST, Direction.EAST, Direction.EAST),
                List.of(Direction.SOUTH, Direction.SOUTH, Direction.SOUTH));
    }

    @Test
    void pinsOfBoxRotatedCounterclockwiseTest() {
        checkBox(VisualTransformableNode::rotateCounterclockwise,
                List.of(Direction.WEST, Direction.WEST, Direction.WEST),
                List.of(Direction.SOUTH, Direction.SOUTH, Direction.SOUTH));
    }

    @Test
    void pinsOfBoxFlippedHorizontallyTest() {
        checkBox(VisualTransformableNode::flipHorizontal,
                List.of(Direction.WEST, Direction.WEST, Direction.NORTH, Direction.NORTH, Direction.NORTH),
                List.of(Direction.EAST, Direction.EAST, Direction.NORTH, Direction.NORTH, Direction.NORTH));
    }

    @Test
    void pinsOfBoxFlippedVerticallyTest() {
        checkBox(VisualTransformableNode::flipVertical,
                List.of(Direction.NORTH, Direction.NORTH, Direction.EAST, Direction.EAST, Direction.EAST),
                List.of(Direction.SOUTH, Direction.SOUTH, Direction.EAST, Direction.EAST, Direction.EAST));
    }

    @Test
    void pinsOfComponentThatIsNotGateAreMovedTest() {
        checkPinPosition(VisualTransformableNode::rotateClockwise, -1.0, 2.0);
        checkPinPosition(VisualTransformableNode::rotateCounterclockwise, 1.0, -2.0);
        checkPinPosition(VisualTransformableNode::flipHorizontal, -2.0, 1.0);
        checkPinPosition(VisualTransformableNode::flipVertical, 2.0, -1.0);
    }

    private void checkPinPosition(Consumer<VisualFunctionComponent> transformation, double x, double y) {
        // A component with several outputs is drawn as a box, though it has the default render type of a gate
        VisualFunctionComponent component = circuit.createFunctionComponent(null);
        Assertions.assertEquals(RenderType.GATE, component.getRenderType());
        for (int i = 0; i < 2; i++) {
            component.setPositionByDirection(component.createContact(Contact.IOType.OUTPUT), Direction.EAST, false);
        }
        VisualContact contact = component.getVisualContacts().stream().toList().getLast();
        Assertions.assertEquals(new Point2D.Double(2.0, 1.0), contact.getPosition());
        transformation.accept(component);
        Assertions.assertEquals(x, contact.getX(), 0.01);
        Assertions.assertEquals(y, contact.getY(), 0.01);
    }

    private void checkBox(Consumer<VisualFunctionComponent> transformation, List<Direction> directions,
            List<Direction> expectedDirections) {

        VisualFunctionComponent box = circuit.createFunctionComponent(null);
        box.setRenderType(RenderType.BOX);
        for (Direction direction : directions) {
            box.setPositionByDirection(box.createContact(Contact.IOType.INPUT), direction, false);
        }
        transformation.accept(box);
        Assertions.assertEquals(expectedDirections,
                box.getVisualContacts().stream().map(VisualContact::getDirection).toList());
    }

}
