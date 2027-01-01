package org.workcraft.plugins.circuit;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.workcraft.Framework;
import org.workcraft.dom.math.MathConnection;
import org.workcraft.exceptions.DeserialisationException;
import org.workcraft.exceptions.InvalidConnectionException;
import org.workcraft.plugins.circuit.commands.ScanInsertionCommand;
import org.workcraft.plugins.circuit.commands.TestableGateInsertionCommand;
import org.workcraft.plugins.circuit.utils.CircuitUtils;
import org.workcraft.plugins.circuit.utils.GateUtils;
import org.workcraft.plugins.circuit.utils.RefinementUtils;
import org.workcraft.utils.BackendUtils;
import org.workcraft.utils.Hierarchy;
import org.workcraft.utils.PackageUtils;
import org.workcraft.utils.WorkspaceUtils;
import org.workcraft.workspace.ModelEntry;
import org.workcraft.workspace.WorkspaceEntry;

import java.net.URL;
import java.util.*;

class ScanCommandTests {

    @BeforeAll
    static void init() {
        final Framework framework = Framework.getInstance();
        framework.init();
        CircuitSettings.setGateLibrary(BackendUtils.getTemplateLibraryPath("workcraft.lib"));
    }

    @Test
    void testScanChainInsertionCommand() throws DeserialisationException {
        CircuitSettings.setTbufData("FF (D, O)");
        CircuitSettings.setTinvData("FF (D, QN)");
        CircuitSettings.setScanSuffix("_SCAN");
        CircuitSettings.setScaninData("scanin / SI");
        CircuitSettings.setScanoutData("scanout / SO");
        CircuitSettings.setScanckData("scanen / SE");
        CircuitSettings.setScanckData("scanck / CK");
        CircuitSettings.setScantmData(null);
        CircuitSettings.setUseIndividualScan(false);
        CircuitSettings.setUseScanInitialisation(false);
        CircuitSettings.setScanoutBufferingStyle(CircuitSettings.ScanoutBufferingStyle.BUFFER_NEEDED);


        String workName = PackageUtils.getPackagePath(getClass(), "scan-bufs_invs_boxes.circuit.work");

        final Framework framework = Framework.getInstance();
        final ClassLoader classLoader = ClassLoader.getSystemClassLoader();
        URL url = classLoader.getResource(workName);
        WorkspaceEntry we = framework.loadWork(url.getFile());
        Circuit circuit = WorkspaceUtils.getAs(we, Circuit.class);

        Assertions.assertEquals(3, getHangingContactCount(circuit));

        Set<String> expectedInputSignals = new HashSet<>(Arrays.asList("in0", "in1", "in2", "in3", "in4", "in4a", "in4b", "in5"));
        Assertions.assertEquals(expectedInputSignals, RefinementUtils.getInputSignals(circuit));

        Set<String> expectedOutputSignals = new HashSet<>(Arrays.asList("out0", "out1", "out2", "out3", "out4", "out5"));
        Assertions.assertEquals(expectedOutputSignals, RefinementUtils.getOutputSignals(circuit));

        Map<String, Integer> expectedModuleInstanceCount = new HashMap<>();
        expectedModuleInstanceCount.put("BUF", 6);
        expectedModuleInstanceCount.put("INV", 3);
        expectedModuleInstanceCount.put("NAND2", 2);
        expectedModuleInstanceCount.put("OR2", 2);
        Assertions.assertEquals(expectedModuleInstanceCount, getConnectedModuleCount(circuit));

        Map<String, Integer> expectedSignalConnections = new HashMap<>();
        expectedSignalConnections.put("in0", 1);
        expectedSignalConnections.put("in1", 1);
        expectedSignalConnections.put("in2", 1);
        expectedSignalConnections.put("in3", 1);
        expectedSignalConnections.put("in4", 1);
        expectedSignalConnections.put("in4a", 1);
        expectedSignalConnections.put("in4b", 1);
        expectedSignalConnections.put("in5", 1);
        expectedSignalConnections.put("out0", 1);
        expectedSignalConnections.put("out1", 1);
        expectedSignalConnections.put("out2", 1);
        expectedSignalConnections.put("out3", 1);
        expectedSignalConnections.put("out4", 1);
        expectedSignalConnections.put("out5", 1);
        Assertions.assertEquals(expectedSignalConnections, getSignalConnectionCount(circuit));

        // Insert testable gates
        new TestableGateInsertionCommand().run(we);

        Assertions.assertEquals(3, getHangingContactCount(circuit));
        Assertions.assertEquals(expectedInputSignals, RefinementUtils.getInputSignals(circuit));
        Assertions.assertEquals(expectedOutputSignals, RefinementUtils.getOutputSignals(circuit));

        expectedModuleInstanceCount.put("BUF", 6 - 2); // 2x BUF converted into FF
        expectedModuleInstanceCount.put("INV", 3 - 2); // 2x INV converted into FF
        expectedModuleInstanceCount.put("FF", 5);
        expectedModuleInstanceCount.put("OR2", 2 - 1);  // 1x OR2 split into NOR2 and FF
        expectedModuleInstanceCount.put("NOR2", 1);
        Assertions.assertEquals(expectedModuleInstanceCount, getConnectedModuleCount(circuit));

        Assertions.assertEquals(expectedSignalConnections, getSignalConnectionCount(circuit));

        // Insert scan
        new ScanInsertionCommand().run(we);

        Assertions.assertEquals(0, getHangingContactCount(circuit));

        expectedInputSignals.addAll(Arrays.asList("scanin", "scanen", "scanck"));
        Assertions.assertEquals(expectedInputSignals, RefinementUtils.getInputSignals(circuit));

        expectedOutputSignals.add("scanout");
        Assertions.assertEquals(expectedOutputSignals, RefinementUtils.getOutputSignals(circuit));

        expectedModuleInstanceCount.remove("FF");
        expectedModuleInstanceCount.put("FF_SCAN", 5);
        expectedModuleInstanceCount.put("", 1); // Add 1 complex module
        Assertions.assertEquals(expectedModuleInstanceCount, getConnectedModuleCount(circuit));

        expectedSignalConnections.put("scanin", 1);
        expectedSignalConnections.put("scanout", 1);
        expectedSignalConnections.put("scanen", 6);
        expectedSignalConnections.put("scanck", 5);
        Assertions.assertEquals(expectedSignalConnections, getSignalConnectionCount(circuit));

        framework.closeWork(we);
    }

    @Test
    void testScanIndividualInsertionCommand() throws DeserialisationException {
        CircuitSettings.setTbufData("MUX2 (I0, O)");
        CircuitSettings.setTinvData("NMUX2 (I0, ON)");
        CircuitSettings.setTestInstancePrefix("test_");
        CircuitSettings.setScanSuffix("");
        CircuitSettings.setScaninData("scanin / I1");
        CircuitSettings.setScanoutData("scanout / I0");
        CircuitSettings.setScanckData(null);
        CircuitSettings.setScantmData(null);
        CircuitSettings.setUseIndividualScan(true);
        CircuitSettings.setUseScanInitialisation(true);
        CircuitSettings.setInitialisationInverterInstancePrefix("test_inv_");
        CircuitSettings.setScanoutBufferingStyle(CircuitSettings.ScanoutBufferingStyle.INVERTER_NEEDED);

        String workName = PackageUtils.getPackagePath(getClass(), "scan-bufs_invs_boxes.circuit.work");

        final Framework framework = Framework.getInstance();
        final ClassLoader classLoader = ClassLoader.getSystemClassLoader();
        URL url = classLoader.getResource(workName);
        WorkspaceEntry we = framework.loadWork(url.getFile());
        Circuit circuit = WorkspaceUtils.getAs(we, Circuit.class);

        Assertions.assertEquals(3, getHangingContactCount(circuit));

        Set<String> expectedInputSignals = new HashSet<>(Arrays.asList("in0", "in1", "in2", "in3", "in4", "in4a", "in4b", "in5"));
        Assertions.assertEquals(expectedInputSignals, RefinementUtils.getInputSignals(circuit));

        Set<String> expectedOutputSignals = new HashSet<>(Arrays.asList("out0", "out1", "out2", "out3", "out4", "out5"));
        Assertions.assertEquals(expectedOutputSignals, RefinementUtils.getOutputSignals(circuit));

        Map<String, Integer> expectedModuleInstanceCount = new HashMap<>();
        expectedModuleInstanceCount.put("BUF", 6);
        expectedModuleInstanceCount.put("INV", 3);
        expectedModuleInstanceCount.put("NAND2", 2);
        expectedModuleInstanceCount.put("OR2", 2);
        Assertions.assertEquals(expectedModuleInstanceCount, getConnectedModuleCount(circuit));

        Map<String, Integer> expectedSignalConnections = new HashMap<>();
        expectedSignalConnections.put("in0", 1);
        expectedSignalConnections.put("in1", 1);
        expectedSignalConnections.put("in2", 1);
        expectedSignalConnections.put("in3", 1);
        expectedSignalConnections.put("in4", 1);
        expectedSignalConnections.put("in4a", 1);
        expectedSignalConnections.put("in4b", 1);
        expectedSignalConnections.put("in5", 1);
        expectedSignalConnections.put("out0", 1);
        expectedSignalConnections.put("out1", 1);
        expectedSignalConnections.put("out2", 1);
        expectedSignalConnections.put("out3", 1);
        expectedSignalConnections.put("out4", 1);
        expectedSignalConnections.put("out5", 1);
        Assertions.assertEquals(expectedSignalConnections, getSignalConnectionCount(circuit));

        // Insert testable gates
        new TestableGateInsertionCommand().run(we);

        Assertions.assertEquals(3, getHangingContactCount(circuit));
        Assertions.assertEquals(expectedInputSignals, RefinementUtils.getInputSignals(circuit));
        Assertions.assertEquals(expectedOutputSignals, RefinementUtils.getOutputSignals(circuit));

        expectedModuleInstanceCount.put("OR2", 2 - 1);  // 1x OR2 split into NOR2 and NMUX2
        expectedModuleInstanceCount.put("NOR2", 1);
        expectedModuleInstanceCount.put("INV", 3 - 2); // 2x INV converted into NMUX2
        expectedModuleInstanceCount.put("NMUX2", 3);
        expectedModuleInstanceCount.put("BUF", 6 - 2); // 2x BUF converted into MUX2
        expectedModuleInstanceCount.put("MUX2", 2);
        Assertions.assertEquals(expectedModuleInstanceCount, getConnectedModuleCount(circuit));

        Assertions.assertEquals(expectedSignalConnections, getSignalConnectionCount(circuit));

        // Insert scan
        new ScanInsertionCommand().run(we);

        Assertions.assertEquals(0, getHangingContactCount(circuit));

        expectedInputSignals.addAll(Arrays.asList(
                "scanin__0", "scanin__1", "scanin__2", "scanin__3", "scanin__4", "scanin__5",
                "scanen__0", "scanen__1", "scanen__2", "scanen__3", "scanen__4", "scanen__5"
        ));
        Assertions.assertEquals(expectedInputSignals, RefinementUtils.getInputSignals(circuit));

        expectedOutputSignals.addAll(Arrays.asList(
                "scanout__0", "scanout__1", "scanout__2", "scanout__3", "scanout__4", "scanout__5"
        ));
        Assertions.assertEquals(expectedOutputSignals, RefinementUtils.getOutputSignals(circuit));

        // Add 2 inverters for initialisation of testable gates and 2 inverters for direct connections between input and output ports
        expectedModuleInstanceCount.put("INV", 1 + 2 + 2);
        expectedModuleInstanceCount.put("", 1); // Add 1 complex module
        Assertions.assertEquals(expectedModuleInstanceCount, getConnectedModuleCount(circuit));

        expectedSignalConnections.put("in1", 2);
        expectedSignalConnections.put("in3", 2);
        expectedSignalConnections.put("scanin__0", 1);
        expectedSignalConnections.put("scanin__1", 1);
        expectedSignalConnections.put("scanin__2", 1);
        expectedSignalConnections.put("scanin__3", 1);
        expectedSignalConnections.put("scanin__4", 1);
        expectedSignalConnections.put("scanin__5", 1);
        expectedSignalConnections.put("scanout__0", 1);
        expectedSignalConnections.put("scanout__1", 1);
        expectedSignalConnections.put("scanout__2", 1);
        expectedSignalConnections.put("scanout__3", 1);
        expectedSignalConnections.put("scanout__4", 1);
        expectedSignalConnections.put("scanout__5", 1);
        expectedSignalConnections.put("scanen__0", 1);
        expectedSignalConnections.put("scanen__1", 1);
        expectedSignalConnections.put("scanen__2", 1);
        expectedSignalConnections.put("scanen__3", 1);
        expectedSignalConnections.put("scanen__4", 1);
        expectedSignalConnections.put("scanen__5", 1);
        Assertions.assertEquals(expectedSignalConnections, getSignalConnectionCount(circuit));

        framework.closeWork(we);
    }

    @Test
    void testBufferingBufferScanIndividualInsertionCommand() throws DeserialisationException {
        CircuitSettings.setTbufData("MUX2 (I0, O)");
        CircuitSettings.setTinvData("NMUX2 (I0, ON)");
        CircuitSettings.setTestInstancePrefix("test_");
        CircuitSettings.setScanSuffix("");
        CircuitSettings.setScaninData("scanin / I1");
        CircuitSettings.setScanoutData("scanout / I0");
        CircuitSettings.setScanckData(null);
        CircuitSettings.setScantmData(null);
        CircuitSettings.setUseIndividualScan(true);
        CircuitSettings.setUseScanInitialisation(true);
        CircuitSettings.setInitialisationInverterInstancePrefix("test_inv_");
        CircuitSettings.setScanoutBufferingStyle(CircuitSettings.ScanoutBufferingStyle.BUFFER_ALWAYS);

        String workName = PackageUtils.getPackagePath(getClass(), "scan-bufs_invs_boxes.circuit.work");

        final Framework framework = Framework.getInstance();
        final ClassLoader classLoader = ClassLoader.getSystemClassLoader();
        URL url = classLoader.getResource(workName);
        WorkspaceEntry we = framework.loadWork(url.getFile());
        Circuit circuit = WorkspaceUtils.getAs(we, Circuit.class);

        Assertions.assertEquals(3, getHangingContactCount(circuit));

        Set<String> expectedInputSignals = new HashSet<>(Arrays.asList("in0", "in1", "in2", "in3", "in4", "in4a", "in4b", "in5"));
        Assertions.assertEquals(expectedInputSignals, RefinementUtils.getInputSignals(circuit));

        Set<String> expectedOutputSignals = new HashSet<>(Arrays.asList("out0", "out1", "out2", "out3", "out4", "out5"));
        Assertions.assertEquals(expectedOutputSignals, RefinementUtils.getOutputSignals(circuit));

        Map<String, Integer> expectedModuleInstanceCount = new HashMap<>();
        expectedModuleInstanceCount.put("BUF", 6);
        expectedModuleInstanceCount.put("INV", 3);
        expectedModuleInstanceCount.put("NAND2", 2);
        expectedModuleInstanceCount.put("OR2", 2);
        Assertions.assertEquals(expectedModuleInstanceCount, getConnectedModuleCount(circuit));

        Map<String, Integer> expectedSignalConnections = new HashMap<>();
        expectedSignalConnections.put("in0", 1);
        expectedSignalConnections.put("in1", 1);
        expectedSignalConnections.put("in2", 1);
        expectedSignalConnections.put("in3", 1);
        expectedSignalConnections.put("in4", 1);
        expectedSignalConnections.put("in4a", 1);
        expectedSignalConnections.put("in4b", 1);
        expectedSignalConnections.put("in5", 1);
        expectedSignalConnections.put("out0", 1);
        expectedSignalConnections.put("out1", 1);
        expectedSignalConnections.put("out2", 1);
        expectedSignalConnections.put("out3", 1);
        expectedSignalConnections.put("out4", 1);
        expectedSignalConnections.put("out5", 1);
        Assertions.assertEquals(expectedSignalConnections, getSignalConnectionCount(circuit));

        // Insert testable gates
        new TestableGateInsertionCommand().run(we);

        Assertions.assertEquals(3, getHangingContactCount(circuit));
        Assertions.assertEquals(expectedInputSignals, RefinementUtils.getInputSignals(circuit));
        Assertions.assertEquals(expectedOutputSignals, RefinementUtils.getOutputSignals(circuit));

        expectedModuleInstanceCount.put("OR2", 2 - 1);  // 1x OR2 split into NOR2 and NMUX2
        expectedModuleInstanceCount.put("NOR2", 1);
        expectedModuleInstanceCount.put("INV", 3 - 2); // 2x INV converted into NMUX2
        expectedModuleInstanceCount.put("NMUX2", 3);
        expectedModuleInstanceCount.put("BUF", 6 - 2); // 2x BUF converted into MUX2
        expectedModuleInstanceCount.put("MUX2", 2);
        Assertions.assertEquals(expectedModuleInstanceCount, getConnectedModuleCount(circuit));

        Assertions.assertEquals(expectedSignalConnections, getSignalConnectionCount(circuit));

        // Insert scan
        new ScanInsertionCommand().run(we);

        Assertions.assertEquals(0, getHangingContactCount(circuit));

        expectedInputSignals.addAll(Arrays.asList(
                "scanin__0", "scanin__1", "scanin__2", "scanin__3", "scanin__4", "scanin__5",
                "scanen__0", "scanen__1", "scanen__2", "scanen__3", "scanen__4", "scanen__5"
        ));
        Assertions.assertEquals(expectedInputSignals, RefinementUtils.getInputSignals(circuit));

        expectedOutputSignals.addAll(Arrays.asList(
                "scanout__0", "scanout__1", "scanout__2", "scanout__3", "scanout__4", "scanout__5"
        ));
        Assertions.assertEquals(expectedOutputSignals, RefinementUtils.getOutputSignals(circuit));

        expectedModuleInstanceCount.put("INV", 1 + 2); // Add 2 inverters for initialisation of testable gates
        expectedModuleInstanceCount.put("BUF", 4 + 5); // Add 5 buffers for buffering all scanout ports
        expectedModuleInstanceCount.put("", 1); // Add 1 complex module
        Assertions.assertEquals(expectedModuleInstanceCount, getConnectedModuleCount(circuit));

        expectedSignalConnections.put("in1", 2);
        expectedSignalConnections.put("in3", 2);
        expectedSignalConnections.put("scanin__0", 1);
        expectedSignalConnections.put("scanin__1", 1);
        expectedSignalConnections.put("scanin__2", 1);
        expectedSignalConnections.put("scanin__3", 1);
        expectedSignalConnections.put("scanin__4", 1);
        expectedSignalConnections.put("scanin__5", 1);
        expectedSignalConnections.put("scanout__0", 1);
        expectedSignalConnections.put("scanout__1", 1);
        expectedSignalConnections.put("scanout__2", 1);
        expectedSignalConnections.put("scanout__3", 1);
        expectedSignalConnections.put("scanout__4", 1);
        expectedSignalConnections.put("scanout__5", 1);
        expectedSignalConnections.put("scanen__0", 1);
        expectedSignalConnections.put("scanen__1", 1);
        expectedSignalConnections.put("scanen__2", 1);
        expectedSignalConnections.put("scanen__3", 1);
        expectedSignalConnections.put("scanen__4", 1);
        expectedSignalConnections.put("scanen__5", 1);
        Assertions.assertEquals(expectedSignalConnections, getSignalConnectionCount(circuit));

        framework.closeWork(we);
    }

    @Test
    void testBufferingInverterScanIndividualInsertionCommand() throws DeserialisationException {
        CircuitSettings.setTbufData("MUX2 (I0, O)");
        CircuitSettings.setTinvData("NMUX2 (I0, ON)");
        CircuitSettings.setTestInstancePrefix("test_");
        CircuitSettings.setScanSuffix("");
        CircuitSettings.setScaninData("scanin / I1");
        CircuitSettings.setScanoutData("scanout / I0");
        CircuitSettings.setScanckData(null);
        CircuitSettings.setScantmData(null);
        CircuitSettings.setUseIndividualScan(true);
        CircuitSettings.setUseScanInitialisation(true);
        CircuitSettings.setInitialisationInverterInstancePrefix("test_inv_");
        CircuitSettings.setScanoutBufferingStyle(CircuitSettings.ScanoutBufferingStyle.INVERTER_ALWAYS);

        String workName = PackageUtils.getPackagePath(getClass(), "scan-bufs_invs_boxes.circuit.work");

        final Framework framework = Framework.getInstance();
        final ClassLoader classLoader = ClassLoader.getSystemClassLoader();
        URL url = classLoader.getResource(workName);
        WorkspaceEntry we = framework.loadWork(url.getFile());
        Circuit circuit = WorkspaceUtils.getAs(we, Circuit.class);

        Assertions.assertEquals(3, getHangingContactCount(circuit));

        Set<String> expectedInputSignals = new HashSet<>(Arrays.asList("in0", "in1", "in2", "in3", "in4", "in4a", "in4b", "in5"));
        Assertions.assertEquals(expectedInputSignals, RefinementUtils.getInputSignals(circuit));

        Set<String> expectedOutputSignals = new HashSet<>(Arrays.asList("out0", "out1", "out2", "out3", "out4", "out5"));
        Assertions.assertEquals(expectedOutputSignals, RefinementUtils.getOutputSignals(circuit));

        Map<String, Integer> expectedModuleInstanceCount = new HashMap<>();
        expectedModuleInstanceCount.put("BUF", 6);
        expectedModuleInstanceCount.put("INV", 3);
        expectedModuleInstanceCount.put("NAND2", 2);
        expectedModuleInstanceCount.put("OR2", 2);
        Assertions.assertEquals(expectedModuleInstanceCount, getConnectedModuleCount(circuit));

        Map<String, Integer> expectedSignalConnections = new HashMap<>();
        expectedSignalConnections.put("in0", 1);
        expectedSignalConnections.put("in1", 1);
        expectedSignalConnections.put("in2", 1);
        expectedSignalConnections.put("in3", 1);
        expectedSignalConnections.put("in4", 1);
        expectedSignalConnections.put("in4a", 1);
        expectedSignalConnections.put("in4b", 1);
        expectedSignalConnections.put("in5", 1);
        expectedSignalConnections.put("out0", 1);
        expectedSignalConnections.put("out1", 1);
        expectedSignalConnections.put("out2", 1);
        expectedSignalConnections.put("out3", 1);
        expectedSignalConnections.put("out4", 1);
        expectedSignalConnections.put("out5", 1);
        Assertions.assertEquals(expectedSignalConnections, getSignalConnectionCount(circuit));

        // Insert testable gates
        new TestableGateInsertionCommand().run(we);

        Assertions.assertEquals(3, getHangingContactCount(circuit));
        Assertions.assertEquals(expectedInputSignals, RefinementUtils.getInputSignals(circuit));
        Assertions.assertEquals(expectedOutputSignals, RefinementUtils.getOutputSignals(circuit));

        expectedModuleInstanceCount.put("OR2", 2 - 1);  // 1x OR2 split into NOR2 and NMUX2
        expectedModuleInstanceCount.put("NOR2", 1);
        expectedModuleInstanceCount.put("INV", 3 - 2); // 2x INV converted into NMUX2
        expectedModuleInstanceCount.put("NMUX2", 3);
        expectedModuleInstanceCount.put("BUF", 6 - 2); // 2x BUF converted into MUX2
        expectedModuleInstanceCount.put("MUX2", 2);
        Assertions.assertEquals(expectedModuleInstanceCount, getConnectedModuleCount(circuit));

        Assertions.assertEquals(expectedSignalConnections, getSignalConnectionCount(circuit));

        // Insert scan
        new ScanInsertionCommand().run(we);

        Assertions.assertEquals(0, getHangingContactCount(circuit));

        expectedInputSignals.addAll(Arrays.asList(
                "scanin__0", "scanin__1", "scanin__2", "scanin__3", "scanin__4", "scanin__5",
                "scanen__0", "scanen__1", "scanen__2", "scanen__3", "scanen__4", "scanen__5"
        ));
        Assertions.assertEquals(expectedInputSignals, RefinementUtils.getInputSignals(circuit));

        expectedOutputSignals.addAll(Arrays.asList(
                "scanout__0", "scanout__1", "scanout__2", "scanout__3", "scanout__4", "scanout__5"
        ));
        Assertions.assertEquals(expectedOutputSignals, RefinementUtils.getOutputSignals(circuit));

        expectedModuleInstanceCount.put("INV", 1 + 2 + 5); // Add 2 inverters for initialisation of testable gates and 5 inverters for buffering all scanout ports
        expectedModuleInstanceCount.put("", 1); // Add 1 complex module
        Assertions.assertEquals(expectedModuleInstanceCount, getConnectedModuleCount(circuit));

        expectedSignalConnections.put("in1", 2);
        expectedSignalConnections.put("in3", 2);
        expectedSignalConnections.put("scanin__0", 1);
        expectedSignalConnections.put("scanin__1", 1);
        expectedSignalConnections.put("scanin__2", 1);
        expectedSignalConnections.put("scanin__3", 1);
        expectedSignalConnections.put("scanin__4", 1);
        expectedSignalConnections.put("scanin__5", 1);
        expectedSignalConnections.put("scanout__0", 1);
        expectedSignalConnections.put("scanout__1", 1);
        expectedSignalConnections.put("scanout__2", 1);
        expectedSignalConnections.put("scanout__3", 1);
        expectedSignalConnections.put("scanout__4", 1);
        expectedSignalConnections.put("scanout__5", 1);
        expectedSignalConnections.put("scanen__0", 1);
        expectedSignalConnections.put("scanen__1", 1);
        expectedSignalConnections.put("scanen__2", 1);
        expectedSignalConnections.put("scanen__3", 1);
        expectedSignalConnections.put("scanen__4", 1);
        expectedSignalConnections.put("scanen__5", 1);
        Assertions.assertEquals(expectedSignalConnections, getSignalConnectionCount(circuit));

        framework.closeWork(we);
    }

    @Test
    void testScanChainInsertionWithoutScanComponents() throws InvalidConnectionException {
        testInsertionWithoutScanComponents(false);
    }

    @Test
    void testScanIndividualInsertionWithoutScanComponents() throws InvalidConnectionException {
        testInsertionWithoutScanComponents(true);
    }

    private void testInsertionWithoutScanComponents(boolean useIndividualScan) throws InvalidConnectionException {
        setScanSettings(useIndividualScan);
        VisualCircuit circuit = new VisualCircuit(new Circuit());
        VisualFunctionComponent buffer = GateUtils.createBufferGate(circuit);
        circuit.connect(circuit.getOrCreatePort("in", Contact.IOType.INPUT), buffer.getFirstVisualInput());
        circuit.connect(buffer.getGateOutput(), circuit.getOrCreatePort("out", Contact.IOType.OUTPUT));
        WorkspaceEntry we = createUnchangedWork(circuit);

        new ScanInsertionCommand().run(we);

        Assertions.assertEquals(Map.of("in", 1, "out", 1), getSignalConnectionCount(circuit.getMathModel()));
        Assertions.assertEquals(1, circuit.getVisualFunctionComponents().size());
        Assertions.assertFalse(we.isChanged());
        Framework.getInstance().closeWork(we);
    }

    @Test
    void testScanChainInsertionThroughHierarchy() throws InvalidConnectionException {
        testInsertionThroughHierarchy(false, "");
    }

    @Test
    void testScanIndividualInsertionThroughHierarchy() throws InvalidConnectionException {
        testInsertionThroughHierarchy(true, "__0");
    }

    // There are no path breakers in the circuit itself, only a component whose refinement already has scan
    private void testInsertionThroughHierarchy(boolean useIndividualScan, String suffix)
            throws InvalidConnectionException {

        setScanSettings(useIndividualScan);
        VisualCircuit circuit = new VisualCircuit(new Circuit());
        VisualFunctionComponent component = circuit.createFunctionComponent(null);
        circuit.connect(circuit.getOrCreatePort("in", Contact.IOType.INPUT),
                circuit.getOrCreateContact(component, "in", Contact.IOType.INPUT));

        circuit.connect(circuit.getOrCreateContact(component, "out", Contact.IOType.OUTPUT),
                circuit.getOrCreatePort("out", Contact.IOType.OUTPUT));

        for (String name : List.of("scanin" + suffix, "scanen" + suffix, "scanck")) {
            circuit.getOrCreateContact(component, name, Contact.IOType.INPUT);
        }
        circuit.getOrCreateContact(component, "scanout" + suffix, Contact.IOType.OUTPUT);
        WorkspaceEntry we = createUnchangedWork(circuit);

        new ScanInsertionCommand().run(we);

        Map<String, Integer> expectedSignalConnections = Map.of("in", 1, "out", 1, "scanck", 1,
                "scanin" + suffix, 1, "scanen" + suffix, 1, "scanout" + suffix, 1);

        Assertions.assertEquals(expectedSignalConnections, getSignalConnectionCount(circuit.getMathModel()));
        Assertions.assertEquals(0, getHangingContactCount(circuit.getMathModel()));
        Assertions.assertTrue(we.isChanged());
        Framework.getInstance().closeWork(we);
    }

    private void setScanSettings(boolean useIndividualScan) {
        CircuitSettings.setScaninData("scanin / SI");
        CircuitSettings.setScanoutData("scanout / SO");
        CircuitSettings.setScanckData("scanck / CK");
        CircuitSettings.setScantmData(null);
        CircuitSettings.setUseIndividualScan(useIndividualScan);
        CircuitSettings.setUseScanInitialisation(false);
        CircuitSettings.setScanoutBufferingStyle(CircuitSettings.ScanoutBufferingStyle.BUFFER_NEEDED);
    }

    private WorkspaceEntry createUnchangedWork(VisualCircuit circuit) {
        ModelEntry me = new ModelEntry(new CircuitDescriptor(), circuit);
        WorkspaceEntry we = Framework.getInstance().createWork(me, "scan");
        we.setChanged(false);
        return we;
    }

    private int getHangingContactCount(Circuit circuit) {
        int result = 0;
        for (Contact contact : Hierarchy.getDescendantsOfType(circuit.getRoot(), Contact.class)) {
            if (circuit.getConnections(contact).isEmpty()) {
                result++;
            }
        }
        return result;
    }

    private static Map<String, Integer> getConnectedModuleCount(Circuit circuit) {
        Map<String, Integer> result = new HashMap<>();
        for (CircuitComponent component : circuit.getFunctionComponents()) {
            boolean connected = component.getContacts().stream()
                    .noneMatch(contact -> circuit.getConnections(contact).isEmpty());
            if (connected) {
                String moduleName = component.getModule();
                Integer count = result.getOrDefault(moduleName, 0);
                result.put(moduleName, count + 1);
            }
        }
        return result;
    }

    private static Map<String, Integer> getSignalConnectionCount(Circuit circuit) {
        Map<String, Integer> result = new HashMap<>();
        for (Contact port : circuit.getPorts()) {
            String portName = circuit.getNodeReference(port);
            if (port.isOutput()) {
                Set<MathConnection> connections = circuit.getConnections(port);
                result.put(portName, connections.size());
            } else {
                Collection<Contact> driven = CircuitUtils.findDriven(circuit, port, true);
                result.put(portName, driven.size());
            }
        }
        return result;
    }

}
