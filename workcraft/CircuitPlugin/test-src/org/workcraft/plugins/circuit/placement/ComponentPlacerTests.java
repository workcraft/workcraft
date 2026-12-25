package org.workcraft.plugins.circuit.placement;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.workcraft.Framework;
import org.workcraft.dom.visual.TransformHelper;
import org.workcraft.dom.visual.VisualComponent;
import org.workcraft.dom.visual.connections.VisualConnection;
import org.workcraft.exceptions.InvalidConnectionException;
import org.workcraft.plugins.circuit.Circuit;
import org.workcraft.plugins.circuit.CircuitLayoutSettings;
import org.workcraft.plugins.circuit.Contact;
import org.workcraft.plugins.circuit.VisualCircuit;
import org.workcraft.plugins.circuit.VisualContact;
import org.workcraft.plugins.circuit.VisualFunctionComponent;
import org.workcraft.plugins.circuit.VisualReplicaContact;
import org.workcraft.plugins.circuit.utils.CircuitUtils;
import org.workcraft.plugins.circuit.utils.ConversionUtils;
import org.workcraft.utils.Hierarchy;

import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;

class ComponentPlacerTests {

    private final VisualCircuit circuit = new VisualCircuit(new Circuit());

    @BeforeAll
    static void init() {
        Framework.getInstance().init();
    }

    @Test
    void spreadKeepsDistantPositionsTest() {
        double[] positions = {0.0, 5.0, 20.0};
        ComponentPlacer.spread(positions, new double[]{0.0, 4.0, 4.0});
        Assertions.assertArrayEquals(new double[]{0.0, 5.0, 20.0}, positions);
    }

    @Test
    void spreadKeepsOneOfClosePositionsTest() {
        double[] positions = {0.0, 10.0, 10.0, 11.0};
        ComponentPlacer.spread(positions, new double[]{0.0, 4.0, 4.0, 4.0});
        Assertions.assertArrayEquals(new double[]{0.0, 6.0, 10.0, 14.0}, positions);
    }

    @Test
    void spreadKeepsDistanceBetweenGroupsTest() {
        // The kept position of the first three is further than the last one wants to be
        double[] positions = {10.0, 10.0, -8.0, 7.0};
        ComponentPlacer.spread(positions, new double[]{0.0, 1.0, 1.0, 1.0});
        Assertions.assertArrayEquals(new double[]{9.0, 10.0, 11.0, 12.0}, positions);
    }

    @Test
    void orderFollowsConnectionsTest() throws InvalidConnectionException {
        VisualContact port1 = createPort("in1", Contact.IOType.INPUT);
        VisualContact port2 = createPort("in2", Contact.IOType.INPUT);
        VisualContact port3 = createPort("out1", Contact.IOType.OUTPUT);
        VisualContact port4 = createPort("out2", Contact.IOType.OUTPUT);
        VisualFunctionComponent component1 = createComponent(port2);
        VisualFunctionComponent component2 = createComponent(port1);
        circuit.connect(component1.getFirstVisualOutput(), port3);
        circuit.connect(component2.getFirstVisualOutput(), port4);
        new ComponentPlacer(circuit).place();

        Assertions.assertTrue(port1.getX() < component1.getX());
        Assertions.assertTrue(component1.getX() < port3.getX());
        Assertions.assertNotEquals(component1.getY(), component2.getY());
        // All wires are straight
        Assertions.assertEquals(component1.getY(), port2.getY());
        Assertions.assertEquals(component1.getY(), port3.getY());
        Assertions.assertEquals(component2.getY(), port1.getY());
        Assertions.assertEquals(component2.getY(), port4.getY());
    }

    @Test
    void neighboursWithCrossedWiresAreSwappedTest() throws InvalidConnectionException {
        VisualContact port1 = createPort("in1", Contact.IOType.INPUT);
        VisualContact port2 = createPort("in2", Contact.IOType.INPUT);
        createComponent(port2, port1);
        createComponent(port1);
        createComponent(port2, port1);
        new ComponentPlacer(circuit).place();
        // Two components with the same ports always have a crossing
        Assertions.assertEquals(1, countCrossings());
    }

    @Test
    void neighboursWithParallelWiresAreNotSwappedTest() throws InvalidConnectionException {
        VisualContact port1 = createPort("in1", Contact.IOType.INPUT);
        VisualContact port2 = createPort("in2", Contact.IOType.INPUT);
        VisualFunctionComponent component1 = createComponent(port1);
        VisualFunctionComponent component2 = createComponent(port2, port1);
        circuit.connect(component1.getFirstVisualOutput(), createPort("out1", Contact.IOType.OUTPUT));
        circuit.connect(component2.getFirstVisualOutput(), createPort("out2", Contact.IOType.OUTPUT));
        new ComponentPlacer(circuit).place();
        Assertions.assertEquals(0, countCrossings());
    }

    private int countCrossings() {
        int result = 0;
        Collection<VisualConnection> connections = Hierarchy.getDescendantsOfType(circuit.getRoot(),
                VisualConnection.class);

        for (VisualConnection first : connections) {
            for (VisualConnection second : connections) {
                Point2D from1 = first.getFirstCenter();
                Point2D to1 = first.getSecondCenter();
                Point2D from2 = second.getFirstCenter();
                Point2D to2 = second.getSecondCenter();
                boolean isSameLayer = (from1.getX() < to2.getX()) && (from2.getX() < to1.getX());
                if (isSameLayer && (from1.getY() < from2.getY()) && (to1.getY() > to2.getY())) {
                    result++;
                }
            }
        }
        return result;
    }

    @Test
    void oneOfWiresIsStraightTest() throws InvalidConnectionException {
        VisualContact port = createPort("in", Contact.IOType.INPUT);
        List<Double> positions = new ArrayList<>();
        List<VisualFunctionComponent> components = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            components.add(createComponent(port));
        }
        new ComponentPlacer(circuit).place();
        components.forEach(component -> positions.add(component.getY()));
        Assertions.assertTrue(positions.contains(port.getY()));
    }

    @Test
    void undrivenComponentPrecedesDrivenOneTest() throws InvalidConnectionException {
        VisualFunctionComponent constant = createComponent();
        constant.createContact(Contact.IOType.OUTPUT);
        VisualFunctionComponent component = createComponent(createPort("in1", Contact.IOType.INPUT),
                createPort("in2", Contact.IOType.INPUT));

        VisualFunctionComponent drivenComponent = createComponent(component.getFirstVisualOutput());
        circuit.connect(constant.getFirstVisualOutput(), drivenComponent.createContact(Contact.IOType.INPUT));
        new ComponentPlacer(circuit).place();
        Assertions.assertEquals(component.getX(), constant.getX());
        Assertions.assertTrue(constant.getX() < drivenComponent.getX());
    }

    @Test
    void basicGatesOfAdjacentPinsTest() throws InvalidConnectionException {
        VisualContact port = createPort("in", Contact.IOType.INPUT);
        VisualFunctionComponent gate1 = createComponent(port);
        VisualFunctionComponent gate2 = createComponent(port);
        VisualFunctionComponent component = createComponent(gate1.getFirstVisualOutput(), gate2.getFirstVisualOutput());
        new ComponentPlacer(circuit).place();

        Assertions.assertEquals(gate1.getX(), gate2.getX());
        Assertions.assertTrue(gate1.getBoundingBox().getMaxX() < component.getBoundingBox().getMinX());
        double gap = component.getBoundingBox().getMinX() - gate1.getBoundingBox().getMaxX();
        Assertions.assertTrue(gap < 2.0);
        double distance = Math.abs(gate1.getY() - gate2.getY());
        Assertions.assertTrue(distance >= gate1.getBoundingBox().getHeight() + 0.5);
    }

    @Test
    void basicGateIsLevelWithPinOffGridTest() throws InvalidConnectionException {
        VisualContact port = createPort("in", Contact.IOType.INPUT);
        VisualFunctionComponent gate = createComponent(port);
        VisualFunctionComponent component = createComponent(gate.getFirstVisualOutput());
        component.createContact(Contact.IOType.INPUT);
        VisualContact pin = component.getFirstVisualInput();
        pin.setY(0.25);
        new ComponentPlacer(circuit).place();
        Assertions.assertEquals(pin.getRootSpaceY(), gate.getFirstVisualOutput().getRootSpaceY());
        Assertions.assertEquals(TransformHelper.snapP5(component.getY()), component.getY());
        Assertions.assertEquals(pin.getRootSpaceY(), port.getRootSpaceY());
    }

    @Test
    void oneOfCloseBasicGatesIsLevelWithPinTest() throws InvalidConnectionException {
        VisualContact port = createPort("in", Contact.IOType.INPUT);
        VisualFunctionComponent gate1 = createComponent(port);
        VisualFunctionComponent gate2 = createComponent(port);
        VisualFunctionComponent component = createComponent(gate1.getFirstVisualOutput(), gate2.getFirstVisualOutput());
        new ComponentPlacer(circuit).place();
        List<Double> pinPositions = component.getVisualInputs().stream().map(VisualContact::getRootSpaceY).toList();
        Assertions.assertTrue(pinPositions.contains(gate1.getY()) || pinPositions.contains(gate2.getY()));
    }

    @Test
    void basicGatesCreatedAfterTheirComponentTest() throws InvalidConnectionException {
        VisualContact port = createPort("in", Contact.IOType.INPUT);
        VisualFunctionComponent component = createComponent();
        VisualContact upperPin = component.createContact(Contact.IOType.INPUT);
        VisualContact lowerPin = component.createContact(Contact.IOType.INPUT);
        component.setContactsDefaultPosition();
        Assertions.assertTrue(upperPin.getY() < lowerPin.getY());
        VisualFunctionComponent lowerGate = createComponent(port);
        VisualFunctionComponent upperGate = createComponent(port);
        circuit.connect(lowerGate.getFirstVisualOutput(), lowerPin);
        circuit.connect(upperGate.getFirstVisualOutput(), upperPin);
        new ComponentPlacer(circuit).place();
        Assertions.assertTrue(upperGate.getY() < lowerGate.getY());
        Assertions.assertEquals(upperGate.getX(), lowerGate.getX());
        Assertions.assertTrue(getGap(lowerGate, component) < 2.0);
        Assertions.assertTrue(getGap(port, lowerGate) < CircuitLayoutSettings.getSpacingHorizontal());
    }

    @Test
    void basicGateHasSpaceNextToPortTest() throws InvalidConnectionException {
        VisualContact port = createPort("in", Contact.IOType.INPUT);
        VisualFunctionComponent gate = createComponent(port);
        createComponent(gate.getFirstVisualOutput(), createPort("other", Contact.IOType.INPUT));
        new ComponentPlacer(circuit).place();
        Assertions.assertTrue(getGap(port, gate) >= 0.5 * CircuitLayoutSettings.getSpacingHorizontal());
    }

    @Test
    void layersFollowConnectionsInAnyOrderTest() throws InvalidConnectionException {
        List<VisualFunctionComponent> components = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            components.addFirst(createComponent());
        }
        circuit.connect(createPort("in", Contact.IOType.INPUT), components.getFirst().createContact(Contact.IOType.INPUT));
        for (int i = 1; i < 4; i++) {
            circuit.connect(components.get(i - 1).getFirstVisualOutput(),
                    components.get(i).createContact(Contact.IOType.INPUT));
        }
        new ComponentPlacer(circuit).place();
        for (int i = 1; i < 4; i++) {
            Assertions.assertTrue(components.get(i - 1).getX() < components.get(i).getX());
        }
    }

    @Test
    void loopWithoutPortsTest() throws InvalidConnectionException {
        VisualFunctionComponent component1 = createComponent();
        VisualFunctionComponent component2 = createComponent(component1.getFirstVisualOutput());
        circuit.connect(component2.getFirstVisualOutput(), component1.createContact(Contact.IOType.INPUT));
        new ComponentPlacer(circuit).place();
        Assertions.assertTrue(component1.getX() < component2.getX());
    }

    @Test
    void unconnectedComponentsShareLayerTest() throws InvalidConnectionException {
        VisualFunctionComponent component1 = createComponent();
        VisualFunctionComponent component2 = createComponent();
        VisualFunctionComponent component3 = createComponent();
        new ComponentPlacer(circuit).place();
        Assertions.assertEquals(component1.getX(), component2.getX());
        Assertions.assertEquals(component1.getX(), component3.getX());
        assertNoOverlaps(List.of(component1, component2, component3));
    }

    @Test
    void componentsOfShortLayerStayTogetherTest() throws InvalidConnectionException {
        VisualContact port = createPort("in", Contact.IOType.INPUT);
        VisualFunctionComponent component1 = createComponent(port, createPort("other", Contact.IOType.INPUT));
        VisualFunctionComponent component2 = createComponent(port, component1.getFirstVisualOutput());
        new ComponentPlacer(circuit).place();
        Assertions.assertEquals(component1.getX(), component2.getX());
    }

    @Test
    void tallLayerIsSplitByConnectionsTest() throws InvalidConnectionException {
        VisualContact port = createPort("in", Contact.IOType.INPUT);
        VisualFunctionComponent component1 = createComponent(port, createPort("other", Contact.IOType.INPUT));
        VisualFunctionComponent component2 = createComponent(port, component1.getFirstVisualOutput());
        VisualFunctionComponent component3 = createComponent(port, component2.getFirstVisualOutput());
        VisualContact outputPort = createPort("out", Contact.IOType.OUTPUT);
        circuit.connect(component1.getFirstVisualOutput(), outputPort);
        VisualFunctionComponent otherComponent = createTallLayer(port);
        new ComponentPlacer(circuit).place();
        Assertions.assertTrue(port.getX() < component1.getX());
        Assertions.assertTrue(getGap(port, component1) < CircuitLayoutSettings.getSpacingHorizontal());
        Assertions.assertEquals(otherComponent.getX(), component1.getX());
        Assertions.assertTrue(component1.getX() < component2.getX());
        Assertions.assertTrue(component2.getX() < component3.getX());
        Assertions.assertTrue(component3.getX() < outputPort.getX());
    }

    @Test
    void loopInTallLayerIsSplitTest() throws InvalidConnectionException {
        VisualContact port = createPort("in", Contact.IOType.INPUT);
        VisualFunctionComponent component1 = createComponent(port);
        VisualFunctionComponent component2 = createComponent(port, component1.getFirstVisualOutput());
        circuit.connect(component2.getFirstVisualOutput(), component1.createContact(Contact.IOType.INPUT));
        VisualFunctionComponent otherComponent = createTallLayer(port);
        new ComponentPlacer(circuit).place();
        double firstX = Math.min(component1.getX(), component2.getX());
        Assertions.assertEquals(otherComponent.getX(), firstX);
        Assertions.assertTrue(firstX < Math.max(component1.getX(), component2.getX()));
    }

    @Test
    void feedbackDoesNotMoveComponentOfTallLayerTest() throws InvalidConnectionException {
        VisualContact port = createPort("in", Contact.IOType.INPUT);
        VisualFunctionComponent component1 = createComponent(port, createPort("other", Contact.IOType.INPUT));
        VisualFunctionComponent component2 = createComponent(component1.getFirstVisualOutput(),
                createComponent().getFirstVisualOutput());

        VisualFunctionComponent component3 = createComponent(port, component2.getFirstVisualOutput());
        createTallLayer(port);
        new ComponentPlacer(circuit).place();
        Assertions.assertEquals(component1.getX(), component3.getX());
        Assertions.assertTrue(component3.getX() < component2.getX());
    }

    @Test
    void tallLayerWithoutPortsTest() throws InvalidConnectionException {
        VisualFunctionComponent component1 = createComponent();
        VisualFunctionComponent component2 = createComponent(component1.getFirstVisualOutput());
        VisualFunctionComponent otherComponent = createTallLayer();
        new ComponentPlacer(circuit).place();
        Assertions.assertEquals(otherComponent.getX(), component1.getX());
        Assertions.assertTrue(component1.getX() < component2.getX());
    }

    @Test
    void tallLayerOfPortsTest() {
        List<VisualContact> ports = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            ports.add(createPort("in" + i, Contact.IOType.INPUT));
        }
        new ComponentPlacer(circuit).place();
        assertNoOverlaps(ports);
    }

    private VisualFunctionComponent createTallLayer(VisualContact... drivers) throws InvalidConnectionException {
        VisualFunctionComponent component = createComponent(drivers);
        for (int i = 0; i < 20; i++) {
            createComponent(drivers);
        }
        return component;
    }

    @Test
    void portsAreCloserThanOtherLayersTest() throws InvalidConnectionException {
        VisualContact inputPort = createPort("in", Contact.IOType.INPUT);
        VisualFunctionComponent component1 = createComponent(inputPort);
        VisualFunctionComponent component2 = createComponent(component1.getFirstVisualOutput());
        VisualContact outputPort = createPort("out", Contact.IOType.OUTPUT);
        circuit.connect(component2.getFirstVisualOutput(), outputPort);
        new ComponentPlacer(circuit).place();
        double spacing = CircuitLayoutSettings.getSpacingHorizontal();
        Assertions.assertEquals(0.5 * spacing, getGap(inputPort, component1), 0.5);
        Assertions.assertEquals(spacing, getGap(component1, component2), 0.5);
        Assertions.assertEquals(0.5 * spacing, getGap(component2, outputPort), 0.5);
    }

    @Test
    void layersWithManyWiresAreFartherApartTest() throws InvalidConnectionException {
        VisualContact port1 = createPort("in1", Contact.IOType.INPUT);
        VisualContact port2 = createPort("in2", Contact.IOType.INPUT);
        List<VisualContact> drivers = new ArrayList<>();
        for (int i = 0; i < 16; i++) {
            drivers.add(createComponent(port1, port2).getFirstVisualOutput());
        }
        VisualFunctionComponent component = createComponent(drivers.toArray(VisualContact[]::new));
        new ComponentPlacer(circuit).place();
        // The wires of the upper half and those of the lower half are side by side
        double gap = getGap((VisualFunctionComponent) drivers.getFirst().getParent(), component);
        Assertions.assertEquals(9.0, gap, 0.5);
    }

    @Test
    void wiresOfOneNetNeedNoExtraSpaceTest() throws InvalidConnectionException {
        VisualFunctionComponent driver = createComponent(createPort("in", Contact.IOType.INPUT));
        VisualFunctionComponent driven = createTallLayer(driver.getFirstVisualOutput());
        new ComponentPlacer(circuit).place();
        Assertions.assertEquals(CircuitLayoutSettings.getSpacingHorizontal(), getGap(driver, driven), 0.5);
    }

    @Test
    void wiresThroughLayerHaveSpaceBetweenComponentsTest() throws InvalidConnectionException {
        VisualFunctionComponent driver = createComponent(createPort("in", Contact.IOType.INPUT));
        List<VisualContact> pins = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            pins.add(driver.createContact(Contact.IOType.OUTPUT));
        }
        driver.setContactsDefaultPosition();
        pins.sort(Comparator.comparingDouble(VisualContact::getY));
        VisualFunctionComponent upper = createComponent(pins.getFirst());
        VisualFunctionComponent lower = createComponent(pins.getLast());
        for (VisualContact pin : pins.subList(1, 4)) {
            circuit.connect(pin, createPort("out" + pins.indexOf(pin), Contact.IOType.OUTPUT));
        }
        new ComponentPlacer(circuit).place();
        double gap = getVerticalGap(upper, lower);
        // One of the three wires fits in the vertical spacing
        Assertions.assertEquals(CircuitLayoutSettings.getSpacingVertical() + 1.0, gap, 0.25);
    }

    @Test
    void wiresToNextLayerNeedNoSpaceBetweenComponentsTest() throws InvalidConnectionException {
        VisualFunctionComponent upper = createComponent(createPort("in1", Contact.IOType.INPUT));
        VisualFunctionComponent lower = createComponent(createPort("in2", Contact.IOType.INPUT));
        createComponent(upper.getFirstVisualOutput(), upper.createContact(Contact.IOType.OUTPUT),
                lower.getFirstVisualOutput(), lower.createContact(Contact.IOType.OUTPUT));

        upper.setContactsDefaultPosition();
        lower.setContactsDefaultPosition();
        new ComponentPlacer(circuit).place();
        double gap = getVerticalGap(upper, lower);
        Assertions.assertEquals(CircuitLayoutSettings.getSpacingVertical(), gap, 0.5);
    }

    @Test
    void replicaHasSpaceNextToPinTest() throws InvalidConnectionException {
        VisualFunctionComponent component1 = createComponent(createPort("in", Contact.IOType.INPUT));
        VisualContact port = createPort("port_with_long_name", Contact.IOType.INPUT);
        VisualFunctionComponent component2 = createComponent(component1.getFirstVisualOutput(), port);
        VisualContact pin = component2.getVisualInputs().stream()
                .filter(contact -> CircuitUtils.findDriver(circuit, contact, false) == port)
                .findFirst().orElseThrow();

        ConversionUtils.replicateDriverContact(circuit, pin);
        VisualReplicaContact replica = circuit.getVisualReplicaContacts().iterator().next();
        new ComponentPlacer(circuit).place();
        double left = pin.getRootSpaceX() - 0.5 - replica.getBoundingBoxInLocalSpace().getWidth();
        double right = circuit.getVisualPorts().stream()
                .mapToDouble(contact -> contact.getBoundingBox().getMaxX())
                .max().orElseThrow();

        Assertions.assertEquals(0.5 * CircuitLayoutSettings.getSpacingHorizontal(), left - right, 0.5);
    }

    @Test
    void componentsConnectedByReplicaShareLayerTest() throws InvalidConnectionException {
        VisualFunctionComponent component1 = createComponent();
        VisualFunctionComponent component2 = createComponent(component1.getFirstVisualOutput());
        component2.createContact(Contact.IOType.INPUT);
        ConversionUtils.replicateDriverContact(circuit, component2.getFirstVisualInput());
        new ComponentPlacer(circuit).place();
        assertNoOverlaps(List.of(component1, component2));
        Assertions.assertEquals(component1.getX(), component2.getX());
    }

    private static double getVerticalGap(VisualComponent upper, VisualComponent lower) {
        return lower.getY() + ComponentBlock.getBounds(lower).getMinY()
                - upper.getY() - ComponentBlock.getBounds(upper).getMaxY();
    }

    private static double getGap(VisualComponent left, VisualComponent right) {
        return right.getBoundingBox().getMinX() - left.getBoundingBox().getMaxX();
    }

    @Test
    void partsWithoutCommonWiresStayCloseTest() throws InvalidConnectionException {
        // The pins of this loop never level, so it moves away while the blocks are aligned
        VisualFunctionComponent component1 = createComponent();
        VisualFunctionComponent component2 = createComponent(component1.getFirstVisualOutput());
        component2.createContact(Contact.IOType.INPUT);
        component2.setContactsDefaultPosition();
        circuit.connect(component2.getFirstVisualOutput(), component1.createContact(Contact.IOType.INPUT));
        component1.createContact(Contact.IOType.INPUT);
        component1.setContactsDefaultPosition();
        VisualContact port = createPort("in", Contact.IOType.INPUT);
        new ComponentPlacer(circuit).place();
        double distance = Math.abs(component1.getY() - port.getY());
        Assertions.assertTrue(distance < component1.getBoundingBox().getHeight() + 5.0);
        Assertions.assertTrue(Math.abs(component1.getY() + port.getY()) < 5.0);
    }

    @Test
    void partsWithCommonWireStayCloseTest() throws InvalidConnectionException {
        VisualContact port1 = createPort("in1", Contact.IOType.INPUT);
        VisualContact port2 = createPort("in2", Contact.IOType.INPUT);
        VisualContact port3 = createPort("in3", Contact.IOType.INPUT);
        // Two components of the same layer move away together, as one drives another
        VisualFunctionComponent component1 = createComponent(port3, port2);
        VisualFunctionComponent component2 = createComponent(port3, port1);
        VisualFunctionComponent component3 = createComponent(port2, component1.getFirstVisualOutput());
        circuit.connect(component3.getFirstVisualOutput(), createPort("out1", Contact.IOType.OUTPUT));
        circuit.connect(component2.getFirstVisualOutput(), createPort("out2", Contact.IOType.OUTPUT));
        circuit.connect(component1.getFirstVisualOutput(), createPort("out3", Contact.IOType.OUTPUT));
        new ComponentPlacer(circuit).place();
        Assertions.assertTrue(Math.abs(component1.getY() - component2.getY()) < 10.0);
        assertNoOverlaps(List.of(component1, component2, component3));
    }

    private VisualContact createPort(String name, Contact.IOType type) {
        return circuit.getOrCreatePort(name, type);
    }

    private VisualFunctionComponent createComponent(VisualContact... drivers) throws InvalidConnectionException {
        VisualFunctionComponent component = circuit.createFunctionComponent(null);
        component.createContact(Contact.IOType.OUTPUT);
        for (VisualContact driver : drivers) {
            circuit.connect(driver, component.createContact(Contact.IOType.INPUT));
        }
        component.setContactsDefaultPosition();
        return component;
    }

    private static void assertNoOverlaps(List<? extends VisualComponent> components) {
        for (VisualComponent first : components) {
            for (VisualComponent second : components) {
                Assertions.assertTrue((first == second) || !first.getBoundingBox().intersects(second.getBoundingBox()));
            }
        }
    }

}
