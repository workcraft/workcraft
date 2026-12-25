package org.workcraft.plugins.circuit;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.ThrowingSupplier;
import org.workcraft.Framework;
import org.workcraft.dom.visual.BoundingBoxHelper;
import org.workcraft.dom.visual.ConnectionHelper;
import org.workcraft.dom.visual.VisualPage;
import org.workcraft.dom.visual.VisualTransformableNode;
import org.workcraft.dom.visual.connections.ControlPoint;
import org.workcraft.dom.visual.connections.VisualConnection;
import org.workcraft.exceptions.DeserialisationException;
import org.workcraft.exceptions.InvalidConnectionException;
import org.workcraft.exceptions.LayoutException;
import org.workcraft.gui.tools.Decorator;
import org.workcraft.plugins.builtin.settings.EditorCommonSettings;
import org.workcraft.plugins.builtin.settings.VisualCommonSettings;
import org.workcraft.plugins.circuit.commands.CircuitLayoutCommand;
import org.workcraft.plugins.circuit.commands.CircuitLayoutPlacementCommand;
import org.workcraft.plugins.circuit.commands.CircuitLayoutRoutingCommand;
import org.workcraft.plugins.circuit.routing.RouterClient;
import org.workcraft.plugins.circuit.utils.CircuitUtils;
import org.workcraft.tasks.BasicProgressMonitor;
import org.workcraft.tasks.ProgressMonitor;
import org.workcraft.tasks.TaskManager;
import org.workcraft.tasks.TaskMonitor;
import org.workcraft.utils.BackendUtils;
import org.workcraft.utils.Hierarchy;
import org.workcraft.utils.LayoutUtils;
import org.workcraft.utils.ModelUtils;
import org.workcraft.utils.PackageUtils;
import org.workcraft.utils.WorkspaceUtils;
import org.workcraft.workspace.WorkspaceEntry;

import java.awt.Graphics2D;
import java.awt.geom.Line2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.stream.IntStream;

class CircuitLayoutCommandTests {

    @BeforeAll
    static void init() {
        final Framework framework = Framework.getInstance();
        framework.init();
        CircuitSettings.setGateLibrary(BackendUtils.getTemplateLibraryPath("workcraft.lib"));
    }

    @Test
    void testBufferTmImport() throws DeserialisationException {
        String workName = PackageUtils.getPackagePath(getClass(), "buffer-tm.circuit.work");
        testImport(workName);
    }

    @Test
    void testCelementTmImport() throws DeserialisationException {
        String workName = PackageUtils.getPackagePath(getClass(), "celement-tm.circuit.work");
        testImport(workName);
    }

    @Test
    void testVmeTmImport() throws DeserialisationException {
        String workName = PackageUtils.getPackagePath(getClass(), "vme-tm.circuit.work");
        testImport(workName);
    }

    private void testImport(String workName) throws DeserialisationException {
        final Framework framework = Framework.getInstance();
        final ClassLoader classLoader = ClassLoader.getSystemClassLoader();
        URL url = classLoader.getResource(workName);

        WorkspaceEntry we = framework.loadWork(url.getFile());
        Set<String> srcInputs = new HashSet<>();
        Set<String> srcOutputs = new HashSet<>();
        Set<String> srcGates = new HashSet<>();
        collectNodes(we, srcInputs, srcOutputs, srcGates);

        CircuitLayoutCommand command = new CircuitLayoutCommand();
        command.execute(we);

        Set<String> dstInputs = new HashSet<>();
        Set<String> dstOutputs = new HashSet<>();
        Set<String> dstGates = new HashSet<>();
        collectNodes(we, dstInputs, dstOutputs, dstGates);

        Assertions.assertEquals(srcInputs, dstInputs);
        Assertions.assertEquals(srcOutputs, dstOutputs);
        Assertions.assertEquals(srcGates, dstGates);

        framework.closeWork(we);
    }

    @Test
    void finishedLayoutIsKeptTest() throws DeserialisationException {
        WorkspaceEntry we = loadVmeTm();
        List<String> geometry = getGeometry(we);
        new CircuitLayoutCommand().execute(we);
        Assertions.assertTrue(we.isChanged());
        Assertions.assertTrue(getBendCount(we) > 0);
        Assertions.assertNotEquals(geometry, getGeometry(we));
        Framework.getInstance().closeWork(we);
    }

    @Test
    void placementLeavesStraightWiresTest() throws DeserialisationException {
        WorkspaceEntry we = loadVmeTm();
        new CircuitLayoutPlacementCommand().execute(we);
        int placementBendCount = getBendCount(we);
        new CircuitLayoutRoutingCommand().execute(we);
        Assertions.assertTrue(placementBendCount < getBendCount(we));
        Framework.getInstance().closeWork(we);
    }

    @Test
    void quickLayoutPlacesComponentsTest() throws DeserialisationException {
        WorkspaceEntry we = loadVmeTm();
        VisualCircuit circuit = WorkspaceUtils.getAs(we, VisualCircuit.class);
        Assertions.assertInstanceOf(CircuitLayoutPlacementCommand.class, circuit.getFallbackLayouter());
        Framework.getInstance().closeWork(we);
    }

    @Test
    void automaticLayoutAsksAboutLargeModelTest() throws DeserialisationException {
        WorkspaceEntry we = loadVmeTm();
        List<String> geometry = getGeometry(we);
        int size = EditorCommonSettings.getLargeModelSize();
        EditorCommonSettings.setLargeModelSize(0);
        try {
            // The question is answered with "Without editor" when there is no GUI
            Assertions.assertFalse(LayoutUtils.attemptLayout(we));
            Assertions.assertEquals(geometry, getGeometry(we));
        } finally {
            EditorCommonSettings.setLargeModelSize(size);
        }
        Assertions.assertTrue(LayoutUtils.attemptLayout(we));
        Assertions.assertNotEquals(geometry, getGeometry(we));
        Framework.getInstance().closeWork(we);
    }

    @Test
    void cancelledLayoutRestoresCircuitTest() throws DeserialisationException {
        WorkspaceEntry we = loadVmeTm();
        List<String> geometry = getGeometry(we);
        runWithCancelCheck(() -> true, () -> {
            new CircuitLayoutCommand().execute(we);
            Assertions.assertEquals(geometry, getGeometry(we));
            Assertions.assertFalse(we.isChanged());

            // The layout itself leaves the components moved, so it is the command that restores them
            Assertions.assertFalse(new CircuitLayoutCommand().layout(WorkspaceUtils.getAs(we, VisualCircuit.class)));
            Assertions.assertNotEquals(geometry, getGeometry(we));
        });

        Framework.getInstance().closeWork(we);
    }

    @Test
    void failedRoutingRestoresCircuitTest() throws DeserialisationException {
        WorkspaceEntry we = loadVmeTm();
        List<String> geometry = getGeometry(we);
        BooleanSupplier failingCheck = () -> {
            throw new IllegalStateException("routing failure");
        };

        runWithCancelCheck(failingCheck,
                () -> Assertions.assertThrows(LayoutException.class, () -> new CircuitLayoutCommand().execute(we)));

        Assertions.assertEquals(geometry, getGeometry(we));
        Assertions.assertFalse(we.isChanged());
        Framework.getInstance().closeWork(we);
    }

    @Test
    void repeatedLayoutOfConnectedCircuitTest() throws Throwable {
        checkRepeatedLayout(() -> loadCircuit("vme-tm.circuit.work"));
    }

    @Test
    void repeatedLayoutOfCircuitWithJointsTest() throws Throwable {
        checkRepeatedLayout(() -> {
            VisualCircuit circuit = loadCircuit("charge-tm.circuit.work");
            new CircuitLayoutCommand().layout(circuit);
            return circuit;
        });
    }

    @Test
    void repeatedLayoutOfUnconnectedComponentsTest() throws Throwable {
        checkRepeatedLayout(() -> {
            VisualCircuit circuit = new VisualCircuit(new Circuit());
            for (int i = 0; i < 8; i++) {
                circuit.createFunctionComponent(null);
            }
            return circuit;
        });
    }

    @Test
    void repeatedLayoutOfHighFanoutTest() throws Throwable {
        checkRepeatedLayout(() -> {
            VisualCircuit circuit = new VisualCircuit(new Circuit());
            VisualContact driver = circuit.getOrCreatePort("in", Contact.IOType.INPUT);
            for (int i = 0; i < 8; i++) {
                VisualFunctionComponent component = circuit.createFunctionComponent(null);
                circuit.connect(driver, component.createContact(Contact.IOType.INPUT));
            }
            return circuit;
        });
    }

    @Test
    void secondLayoutKeepsComponentsTest() throws InvalidConnectionException {
        VisualCircuit circuit = new VisualCircuit(new Circuit());
        VisualContact driver = circuit.getOrCreatePort("in", Contact.IOType.INPUT);
        for (int i = 0; i < 8; i++) {
            circuit.connect(driver, circuit.createFunctionComponent(null).createContact(Contact.IOType.INPUT));
        }
        new CircuitLayoutCommand().layout(circuit);
        List<Point2D> positions = getComponentPositions(circuit);
        // Joints of the first layout are dissolved, which changes the order of connections
        new CircuitLayoutCommand().layout(circuit);
        Assertions.assertEquals(positions, getComponentPositions(circuit));
    }

    private static List<Point2D> getComponentPositions(VisualCircuit circuit) {
        return circuit.getVisualFunctionComponents().stream().map(VisualFunctionComponent::getPosition).toList();
    }

    private static void checkRepeatedLayout(ThrowingSupplier<VisualCircuit> supplier) throws Throwable {
        // New nodes have other identity hash codes, the same as in another run
        Set<List<String>> results = new HashSet<>();
        for (int i = 0; i < 10; i++) {
            VisualCircuit circuit = supplier.get();
            new CircuitLayoutCommand().layout(circuit);
            results.add(getOrderedGeometry(circuit));
        }
        Assertions.assertEquals(1, results.size());
    }

    @Test
    void wiresOfDifferentNetsStayApartTest() throws DeserialisationException {
        for (String fileName : List.of("vme-tm.circuit.work", "charge-tm.circuit.work", "dlatch-tm.circuit.work",
                "scan-bufs_invs_boxes.circuit.work")) {

            VisualCircuit circuit = loadCircuit(fileName);
            new CircuitLayoutCommand().layout(circuit);
            checkWires(circuit, 0.0);
        }
    }

    @Test
    void wiresStayBetweenPortsTest() throws DeserialisationException {
        checkWiresBetweenPorts();
    }

    @Test
    void wiresStayBetweenPortsWithoutSpacingTest() throws DeserialisationException {
        double spacing = CircuitLayoutSettings.getSpacingHorizontal();
        CircuitLayoutSettings.setSpacingHorizontal(0.0);
        try {
            checkWiresBetweenPorts();
        } finally {
            CircuitLayoutSettings.setSpacingHorizontal(spacing);
        }
    }

    private void checkWiresBetweenPorts() throws DeserialisationException {
        VisualCircuit circuit = loadCircuit("vme-tm.circuit.work");
        new CircuitLayoutCommand().layout(circuit);
        double left = circuit.getVisualPorts().stream().mapToDouble(VisualContact::getX).min().orElseThrow();
        double right = circuit.getVisualPorts().stream().mapToDouble(VisualContact::getX).max().orElseThrow();
        for (VisualConnection connection
                : Hierarchy.getDescendantsOfType(circuit.getRoot(), VisualConnection.class)) {

            Assertions.assertTrue(getPoints(connection).stream()
                    .allMatch(point -> (point.getX() >= left) && (point.getX() <= right)));
        }
    }

    @Test
    void wiresOfUnalignedComponentsStayApartTest() throws DeserialisationException {
        for (int seed = 50; seed < 60; seed++) {
            VisualCircuit circuit = loadCircuit("vme-tm.circuit.work");
            new CircuitLayoutPlacementCommand().layout(circuit);
            Random random = new Random(seed);
            for (VisualFunctionComponent component : circuit.getVisualFunctionComponents()) {
                component.setX(component.getX() + random.nextDouble() - 0.5);
                component.setY(component.getY() + random.nextDouble() - 0.5);
            }
            new CircuitLayoutRoutingCommand().layout(circuit);
            // Wire ends can be slightly skewed to reach the pins
            checkWires(circuit, 0.5);
        }
    }

    @Test
    void jointsStayAwayFromDrivenPinsTest() throws DeserialisationException {
        VisualCircuit circuit = loadCircuit("vme-tm.circuit.work");
        new CircuitLayoutCommand().layout(circuit);
        Collection<VisualJoint> joints = Hierarchy.getDescendantsOfType(circuit.getRoot(), VisualJoint.class);
        Assertions.assertFalse(joints.isEmpty());
        for (VisualContact contact : Hierarchy.getDescendantsOfType(circuit.getRoot(), VisualContact.class)) {
            Point2D position = contact.getRootSpacePosition();
            Assertions.assertTrue(contact.isDriver() || joints.stream()
                    .allMatch(joint -> joint.getRootSpacePosition().distance(position) > 0.3));
        }
    }

    @Test
    void layoutDoesNotDependOnNamesAndLabelsTest() throws DeserialisationException {
        boolean nameVisibility = VisualCommonSettings.getNameVisibility();
        boolean labelVisibility = VisualCommonSettings.getLabelVisibility();
        try {
            Assertions.assertEquals(getPositionsAfterLayout(false), getPositionsAfterLayout(true));
        } finally {
            VisualCommonSettings.setNameVisibility(nameVisibility);
            VisualCommonSettings.setLabelVisibility(labelVisibility);
        }
    }

    private List<Point2D> getPositionsAfterLayout(boolean isVisible) throws DeserialisationException {
        VisualCommonSettings.setNameVisibility(isVisible);
        VisualCommonSettings.setLabelVisibility(isVisible);
        VisualCircuit circuit = loadCircuit("vme-tm.circuit.work");
        for (VisualFunctionComponent component : circuit.getVisualFunctionComponents()) {
            component.setLabel("Label");
        }
        // Names and labels have a size only after they are drawn
        Graphics2D graphics = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB).createGraphics();
        circuit.draw(graphics, Decorator.Empty.INSTANCE);
        graphics.dispose();
        new CircuitLayoutCommand().layout(circuit);
        return Hierarchy.getDescendantsOfType(circuit.getRoot(), VisualTransformableNode.class).stream()
                .map(VisualTransformableNode::getRootSpacePosition)
                .toList();
    }

    @Test
    void wiresAvoidReplicasTest() throws DeserialisationException, InvalidConnectionException {
        VisualCircuit circuit = loadCircuitWithReplicas();
        new CircuitLayoutCommand().layout(circuit);
        for (VisualReplicaContact replica : circuit.getVisualReplicaContacts()) {
            Rectangle2D box = BoundingBoxHelper.expand(replica.getBoundingBox(), -0.1, -0.1);
            for (VisualConnection connection
                    : Hierarchy.getDescendantsOfType(circuit.getRoot(), VisualConnection.class)) {

                Assertions.assertTrue((connection.getFirst() == replica) || !isCrossing(connection, box));
            }
        }
    }

    @Test
    void wireOfReplicaIsNotRoutedTest() throws InvalidConnectionException {
        VisualCircuit circuit = new VisualCircuit(new Circuit());
        VisualContact driver = circuit.createFunctionComponent(null).createContact(Contact.IOType.OUTPUT);
        VisualContact wiredPort = circuit.getOrCreatePort("out", Contact.IOType.OUTPUT);
        VisualContact replicatedPin = circuit.createFunctionComponent(null).createContact(Contact.IOType.INPUT);
        wiredPort.setPosition(new Point2D.Double(10.0, 0.0));
        ((VisualFunctionComponent) replicatedPin.getParent()).setPosition(new Point2D.Double(10.0, 10.0));
        circuit.connect(driver, wiredPort);
        circuit.connect(circuit.createVisualReplica(driver, VisualReplicaContact.class, circuit.getRoot()), replicatedPin);
        Assertions.assertEquals(1, new RouterClient().registerObstacles(circuit).getConnections().size());
    }

    @Test
    void wireAvoidsWireOfReplicaTest() throws InvalidConnectionException {
        VisualCircuit circuit = new VisualCircuit(new Circuit());
        VisualContact replicatedDriver = circuit.createFunctionComponent(null).createContact(Contact.IOType.OUTPUT);
        ((VisualFunctionComponent) replicatedDriver.getParent()).setPosition(new Point2D.Double(0.0, 20.0));
        VisualFunctionComponent component = circuit.createFunctionComponent(null);
        VisualContact pin = component.createContact(Contact.IOType.INPUT);
        VisualReplicaContact replica = circuit.createVisualReplica(replicatedDriver, VisualReplicaContact.class,
                circuit.getRoot());

        VisualConnection replicaConnection = circuit.connect(replica, pin);
        replica.setPosition(new Point2D.Double(-12.0, pin.getRootSpaceY()));
        VisualFunctionComponent driverComponent = circuit.createFunctionComponent(null);
        driverComponent.setPosition(new Point2D.Double(-8.0, -4.0));
        VisualFunctionComponent drivenComponent = circuit.createFunctionComponent(null);
        drivenComponent.setPosition(new Point2D.Double(0.0, 4.0));
        VisualConnection connection = circuit.connect(driverComponent.createContact(Contact.IOType.OUTPUT),
                drivenComponent.createContact(Contact.IOType.INPUT));

        new CircuitLayoutRoutingCommand().layout(circuit);
        List<Point2D> replicaPoints = getPoints(replicaConnection);
        Line2D replicaWire = new Line2D.Double(replicaPoints.getFirst(), replicaPoints.getLast());
        Assertions.assertFalse(isCrossing(connection, BoundingBoxHelper.expand(replicaWire.getBounds2D(), 0.0, 0.1)));
    }

    @Test
    void layoutDoesNotDependOnDrawnReplicasTest() throws DeserialisationException, InvalidConnectionException {
        VisualCircuit circuit = loadCircuitWithReplicas();
        new CircuitLayoutCommand().layout(circuit);
        List<String> geometry = getOrderedGeometry(circuit);
        // The names have a size only after they are drawn
        VisualCircuit drawnCircuit = loadCircuitWithReplicas();
        ModelUtils.refreshBoundingBox(drawnCircuit);
        new CircuitLayoutCommand().layout(drawnCircuit);
        Assertions.assertEquals(geometry, getOrderedGeometry(drawnCircuit));
    }

    private VisualCircuit loadCircuitWithReplicas() throws DeserialisationException, InvalidConnectionException {
        VisualCircuit circuit = loadCircuit("vme-tm.circuit.work");
        for (VisualFunctionComponent component : circuit.getVisualFunctionComponents()) {
            if (component.getVisualInputs().size() > 1) {
                VisualContact pin = component.getFirstVisualInput();
                VisualContact driver = CircuitUtils.findDriver(circuit, pin, false);
                circuit.remove(circuit.getConnections(pin).iterator().next());
                circuit.connect(circuit.createVisualReplica(driver, VisualReplicaContact.class, circuit.getRoot()), pin);
            }
        }
        return circuit;
    }

    private static boolean isCrossing(VisualConnection connection, Rectangle2D box) {
        LinkedList<Point2D> points = getPoints(connection);
        return IntStream.range(1, points.size())
                .anyMatch(i -> box.intersectsLine(new Line2D.Double(points.get(i - 1), points.get(i))));
    }

    private static LinkedList<Point2D> getPoints(VisualConnection connection) {
        LinkedList<Point2D> points = ConnectionHelper.getControlPoints(connection);
        points.addFirst(((VisualTransformableNode) connection.getFirst()).getRootSpacePosition());
        points.addLast(((VisualTransformableNode) connection.getSecond()).getRootSpacePosition());
        return points;
    }

    @Test
    void wireBetweenLevelPinsIsStraightTest() throws InvalidConnectionException {
        VisualCircuit circuit = new VisualCircuit(new Circuit());
        VisualFunctionComponent driverComponent = circuit.createFunctionComponent(null);
        VisualContact driver = driverComponent.createContact(Contact.IOType.OUTPUT);
        VisualFunctionComponent drivenComponent = circuit.createFunctionComponent(null);
        VisualContact driven = drivenComponent.createContact(Contact.IOType.INPUT);
        VisualConnection connection = circuit.connect(driver, driven);
        drivenComponent.setPosition(new Point2D.Double(10.0, 0.0));
        // The pin is next to the vertical track through the port, but not exactly on it
        VisualContact port = circuit.getOrCreatePort("in", Contact.IOType.INPUT);
        port.setPosition(new Point2D.Double(driver.getRootSpaceX(), 10.0));
        driverComponent.setX(driverComponent.getX() + 0.0075);
        new CircuitLayoutRoutingCommand().layout(circuit);
        Assertions.assertEquals(List.of(), ConnectionHelper.getControlPoints(connection));
    }

    @Test
    void wiresInDifferentPagesKeepBendsTest() throws InvalidConnectionException {
        VisualCircuit circuit = new VisualCircuit(new Circuit());
        VisualFunctionComponent driverComponent = circuit.createFunctionComponent(null);
        VisualContact driver = driverComponent.createContact(Contact.IOType.OUTPUT);
        List<VisualFunctionComponent> components = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            components.add(circuit.createFunctionComponent(null));
        }
        // Wires inside the page and those leaving it have different local coordinates
        circuit.select(List.of(driverComponent, components.get(3)));
        VisualPage page = circuit.groupPageSelection();
        page.setPosition(new Point2D.Double(-20.0, -30.0));
        for (VisualFunctionComponent component : components) {
            circuit.connect(driver, component.createContact(Contact.IOType.INPUT));
        }
        new CircuitLayoutCommand().layout(circuit);
        checkWires(circuit, 0.0);
    }

    private static void checkWires(VisualCircuit circuit, double maxSkew) {
        Map<VisualConnection, List<Point2D>> wires = new LinkedHashMap<>();
        for (VisualConnection connection
                : Hierarchy.getDescendantsOfType(circuit.getRoot(), VisualConnection.class)) {

            LinkedList<Point2D> points = getPoints(connection);
            wires.put(connection, points);
            for (int i = 1; i < points.size(); i++) {
                double dx = Math.abs(points.get(i).getX() - points.get(i - 1).getX());
                double dy = Math.abs(points.get(i).getY() - points.get(i - 1).getY());
                Assertions.assertTrue(Math.min(dx, dy) < maxSkew + 0.01);
            }
            for (int i = 2; i < points.size(); i++) {
                // There are no redundant points
                Assertions.assertNotEquals(0.0, ConnectionHelper.calcGradient(points.get(i - 2), points.get(i - 1),
                        points.get(i)), 0.001);
            }
        }
        wires.forEach((first, firstPoints) -> wires.forEach((second, secondPoints) -> {
            if (getDriver(circuit, first) != getDriver(circuit, second)) {
                for (int i = 1; i < firstPoints.size(); i++) {
                    Line2D segment = new Line2D.Double(firstPoints.get(i - 1), firstPoints.get(i));
                    secondPoints.forEach(point -> Assertions.assertTrue(segment.ptSegDist(point) > 0.05));
                }
            }
        }));
    }

    private static Contact getDriver(VisualCircuit circuit, VisualConnection connection) {
        return CircuitUtils.findDriver(circuit.getMathModel(), connection.getReferencedConnection(), false);
    }

    private VisualCircuit loadCircuit(String fileName) throws DeserialisationException {
        WorkspaceEntry we = loadWork(fileName);
        VisualCircuit circuit = WorkspaceUtils.getAs(we, VisualCircuit.class);
        Framework.getInstance().closeWork(we);
        return circuit;
    }

    private static void runWithCancelCheck(BooleanSupplier cancelCheck, Runnable action) {
        TaskMonitor observer = new TaskMonitor() {
            @Override
            public <T> ProgressMonitor<T> taskStarting(String description) {
                return new BasicProgressMonitor<>() {
                    @Override
                    public boolean isCancelRequested() {
                        return cancelCheck.getAsBoolean();
                    }
                };
            }
        };

        TaskManager taskManager = Framework.getInstance().getTaskManager();
        taskManager.addObserver(observer);
        try {
            action.run();
        } finally {
            taskManager.removeObserver(observer);
        }
    }

    private WorkspaceEntry loadVmeTm() throws DeserialisationException {
        return loadWork("vme-tm.circuit.work");
    }

    private WorkspaceEntry loadWork(String fileName) throws DeserialisationException {
        String workName = PackageUtils.getPackagePath(getClass(), fileName);
        return Framework.getInstance().loadWork(ClassLoader.getSystemClassLoader().getResource(workName).getFile());
    }

    private static int getBendCount(WorkspaceEntry we) {
        VisualCircuit circuit = WorkspaceUtils.getAs(we, VisualCircuit.class);
        return Hierarchy.getDescendantsOfType(circuit.getRoot(), ControlPoint.class).size();
    }

    private static List<String> getGeometry(WorkspaceEntry we) {
        List<String> result = getOrderedGeometry(WorkspaceUtils.getAs(we, VisualCircuit.class));
        Collections.sort(result);
        return result;
    }

    private static List<String> getOrderedGeometry(VisualCircuit circuit) {
        List<String> result = new ArrayList<>();
        for (VisualTransformableNode node
                : Hierarchy.getDescendantsOfType(circuit.getRoot(), VisualTransformableNode.class)) {

            result.add(node.getClass().getSimpleName() + ' ' + node.getPosition());
        }
        return result;
    }

    private void collectNodes(WorkspaceEntry we, Set<String> inputs, Set<String> outputs, Set<String> gates) {
        Circuit circuit = WorkspaceUtils.getAs(we, Circuit.class);
        for (Contact port: circuit.getPorts()) {
            if (port.isInput()) {
                inputs.add(circuit.getNodeReference(port));
            }
            if (port.isOutput()) {
                outputs.add(circuit.getNodeReference(port));
            }
        }
        for (FunctionComponent component: circuit.getFunctionComponents()) {
            gates.add(component.getModule() + ' ' + circuit.getComponentReference(component));
        }
    }

}
