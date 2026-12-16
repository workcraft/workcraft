package org.workcraft.plugins.circuit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.workcraft.Framework;
import org.workcraft.exceptions.DeserialisationException;
import org.workcraft.exceptions.InvalidConnectionException;
import org.workcraft.formula.And;
import org.workcraft.formula.Not;
import org.workcraft.formula.Or;
import org.workcraft.plugins.circuit.commands.*;
import org.workcraft.plugins.circuit.utils.CircuitUtils;
import org.workcraft.plugins.circuit.utils.CircuitVerificationGoals;
import org.workcraft.plugins.circuit.utils.GateUtils;
import org.workcraft.plugins.mpsat_verification.MpsatVerificationSettings;
import org.workcraft.plugins.mpsat_verification.utils.CachedVerificationUtils;
import org.workcraft.plugins.pcomp.PcompSettings;
import org.workcraft.utils.BackendUtils;
import org.workcraft.utils.DesktopApi;
import org.workcraft.utils.FileUtils;
import org.workcraft.utils.ModelHasher;
import org.workcraft.utils.PackageUtils;
import org.workcraft.utils.WorkspaceUtils;
import org.workcraft.verification.CachedVerification;
import org.workcraft.verification.VerificationGoal;
import org.workcraft.verification.VerificationRecord;
import org.workcraft.verification.VerificationResultStore;
import org.workcraft.workspace.ModelEntry;
import org.workcraft.workspace.WorkspaceEntry;

import java.io.File;
import java.io.IOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Cached results are reused if the tools are made unavailable after the first verification run. In this case
 * a command can return a definite outcome only from the cache, otherwise it fails and returns null.
 */
class CachedVerificationTests {

    @BeforeAll
    static void skipOnMac() {
        Assumptions.assumeFalse(DesktopApi.getOs().isMac());
    }

    @BeforeAll
    static void init() {
        Framework.getInstance().init();
    }

    @BeforeEach
    void enableTools() {
        PcompSettings.setCommand(BackendUtils.getTemplateToolPath("UnfoldingTools", "pcomp"));
        MpsatVerificationSettings.setCommand(BackendUtils.getTemplateToolPath("UnfoldingTools", "mpsat"));
    }

    @AfterEach
    void restoreSettings() {
        enableTools();
    }

    private void disableTools() {
        MpsatVerificationSettings.setCommand(BackendUtils.getTemplateToolPath("UnfoldingTools", "mpsat-missing"));
    }

    private File getResourceFile(String name) throws URISyntaxException {
        URL url = ClassLoader.getSystemClassLoader().getResource(PackageUtils.getPackagePath(getClass(), name));
        return new File(url.toURI());
    }

    @Test
    void testHashesDoNotDependOnLocation() throws DeserialisationException, URISyntaxException, IOException {
        Framework framework = Framework.getInstance();
        String[] circuitHashes = new String[2];
        String[] environmentHashes = new String[2];
        for (int i = 0; i < 2; i++) {
            File directory = FileUtils.createTempDirectory("verification-cache-test-");
            File circuitFile = new File(directory, "celement.circuit.work");
            copyResource("celement.circuit.work", circuitFile);
            copyResource("celement.stg.work", new File(directory, "celement.stg.work"));

            WorkspaceEntry we = framework.loadWork(circuitFile);
            Circuit circuit = WorkspaceUtils.getAs(we, Circuit.class);
            Assertions.assertNotNull(circuit.getEnvironmentFile());
            circuitHashes[i] = ModelHasher.getMathHash(we);
            environmentHashes[i] = ModelHasher.getFileHash(circuit.getEnvironmentFile());
            framework.closeWork(we);
        }
        Assertions.assertEquals(circuitHashes[0], circuitHashes[1]);
        Assertions.assertEquals(environmentHashes[0], environmentHashes[1]);
    }

    private void copyResource(String name, File target) throws URISyntaxException, IOException {
        Files.copy(getResourceFile(name).toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
    }

    private void checkRecord(WorkspaceEntry we, VerificationGoal goal, VerificationRecord.Outcome outcome) {
        VerificationRecord record = new VerificationResultStore(we).getRecord(goal);
        Assertions.assertNotNull(record, goal.getId());
        Assertions.assertEquals(outcome, record.outcome(), goal.getId());
        VerificationRecord.Dependency environment = record.dependencies().get("");
        Assertions.assertNotNull(environment, goal.getId());
        Assertions.assertTrue(environment.file().endsWith("celement.stg.work"), goal.getId());
    }

    @Test
    void testRefinementAndStrictImplementationReuseAndEnvironmentChange()
            throws DeserialisationException, URISyntaxException, IOException {

        File directory = FileUtils.createTempDirectory("verification-cache-test-");
        File circuitFile = new File(directory, "celement.circuit.work");
        File environmentFile = new File(directory, "celement.stg.work");
        copyResource("celement.circuit.work", circuitFile);
        copyResource("celement.stg.work", environmentFile);

        Framework framework = Framework.getInstance();
        WorkspaceEntry we = framework.loadWork(circuitFile);
        Assertions.assertTrue(new RefinementVerificationCommand().execute(we));
        Assertions.assertTrue(new StrictImplementationVerificationCommand().execute(we));
        checkRecord(we, CircuitVerificationGoals.REFINEMENT, VerificationRecord.Outcome.PASS);
        checkRecord(we, CircuitVerificationGoals.STRICT_IMPLEMENTATION, VerificationRecord.Outcome.PASS);

        disableTools();
        Assertions.assertTrue(new RefinementVerificationCommand().execute(we));
        Assertions.assertTrue(new StrictImplementationVerificationCommand().execute(we));

        // Different environment makes the results stale, even though the circuit itself is not changed
        copyResource("celement-deadlock.stg.work", environmentFile);
        Assertions.assertNull(new RefinementVerificationCommand().execute(we));
        Assertions.assertNull(new StrictImplementationVerificationCommand().execute(we));

        // Restoring the environment makes the results valid again
        copyResource("celement.stg.work", environmentFile);
        Assertions.assertTrue(new RefinementVerificationCommand().execute(we));
        Assertions.assertTrue(new StrictImplementationVerificationCommand().execute(we));

        framework.closeWork(we);
    }

    @Test
    void testAuxiliaryPortSettingInvalidatesOnlyOutputPersistency()
            throws DeserialisationException, URISyntaxException, IOException {

        File directory = FileUtils.createTempDirectory("verification-cache-test-");
        File circuitFile = new File(directory, "celement.circuit.work");
        copyResource("celement.circuit.work", circuitFile);
        copyResource("celement.stg.work", new File(directory, "celement.stg.work"));

        String oldRegex = CircuitSettings.getAuxiliaryPortRegex();
        Framework framework = Framework.getInstance();
        WorkspaceEntry we = framework.loadWork(circuitFile);
        try {
            Assertions.assertTrue(new CombinedVerificationCommand().execute(we));
            Circuit circuit = WorkspaceUtils.getAs(we, Circuit.class);
            String outputPortName = circuit.getOutputPorts().iterator().next().getName();
            disableTools();

            // Setting that changes nothing for this circuit keeps all results valid
            CircuitSettings.setAuxiliaryPortRegex("no_such_port");
            Assertions.assertTrue(new OutputPersistencyVerificationCommand().execute(we));

            // Setting that makes an output port ignored changes only the exceptions of output persistency
            CircuitSettings.setAuxiliaryPortRegex(Pattern.quote(outputPortName));
            Assertions.assertTrue(new ConformationVerificationCommand().execute(we));
            Assertions.assertTrue(new DeadlockFreenessVerificationCommand().execute(we));
            Assertions.assertNull(new OutputPersistencyVerificationCommand().execute(we));
            VerificationResultStore store = new VerificationResultStore(we);
            VerificationResultStore.Lookup lookup = store.lookup(CircuitVerificationGoals.OUTPUT_PERSISTENCY,
                    name -> ModelHasher.getFileHash(circuit.getEnvironmentFile()));

            Assertions.assertEquals(VerificationResultStore.Status.STALE, lookup.getStatus());
            Assertions.assertTrue(lookup.getReason().contains("exceptions"), lookup.getReason());
            // The result still describes which ports were ignored when it was obtained
            Assertions.assertEquals("", lookup.getRecord().exceptions());

            // Restoring the setting makes the result valid again
            CircuitSettings.setAuxiliaryPortRegex(oldRegex);
            Assertions.assertTrue(new OutputPersistencyVerificationCommand().execute(we));
        } finally {
            CircuitSettings.setAuxiliaryPortRegex(oldRegex);
            framework.closeWork(we);
        }
    }

    @Test
    void testCombinedCommandResultsDependOnEnvironment()
            throws DeserialisationException, URISyntaxException, IOException {

        File directory = FileUtils.createTempDirectory("verification-cache-test-");
        File circuitFile = new File(directory, "celement.circuit.work");
        File environmentFile = new File(directory, "celement.stg.work");
        copyResource("celement.circuit.work", circuitFile);
        copyResource("celement.stg.work", environmentFile);

        Framework framework = Framework.getInstance();
        WorkspaceEntry we = framework.loadWork(circuitFile);
        Assertions.assertTrue(new CombinedVerificationCommand().execute(we));
        checkRecord(we, CircuitVerificationGoals.CONFORMATION, VerificationRecord.Outcome.PASS);
        checkRecord(we, CircuitVerificationGoals.OUTPUT_PERSISTENCY, VerificationRecord.Outcome.PASS);
        checkRecord(we, CircuitVerificationGoals.DEADLOCK_FREENESS, VerificationRecord.Outcome.PASS);

        disableTools();
        Assertions.assertTrue(new ConformationVerificationCommand().execute(we));
        Assertions.assertTrue(new OutputPersistencyVerificationCommand().execute(we));
        Assertions.assertTrue(new DeadlockFreenessVerificationCommand().execute(we));

        copyResource("celement-deadlock.stg.work", environmentFile);
        Assertions.assertNull(new ConformationVerificationCommand().execute(we));
        Assertions.assertNull(new CombinedVerificationCommand().execute(we));

        framework.closeWork(we);
    }

    /**
     * Environment in .g format, where every signal of the circuit is an elementary cycle. Its hash cannot be
     * obtained, so vacuous results are reported but not stored.
     */
    private File writeElementaryCycleEnvironment(Circuit circuit, File directory) throws IOException {
        Set<String> inputs = CircuitUtils.getInputPortNames(circuit);
        Set<String> outputs = CircuitUtils.getOutputPortNames(circuit);
        List<String> lines = new ArrayList<>();
        lines.add(".inputs " + String.join(" ", inputs));
        lines.add(".outputs " + String.join(" ", outputs));
        lines.add(".graph");
        List<String> markedPlaces = new ArrayList<>();
        List<String> signals = new ArrayList<>(inputs);
        signals.addAll(outputs);
        for (String signal : signals) {
            lines.add(signal + "_0 " + signal + "+");
            lines.add(signal + "+ " + signal + "_1");
            lines.add(signal + "_1 " + signal + "-");
            lines.add(signal + "- " + signal + "_0");
            markedPlaces.add(signal + "_0");
        }
        lines.add(".marking {" + String.join(" ", markedPlaces) + "}");
        lines.add(".end");
        File result = new File(directory, "elementary.g");
        Files.writeString(result.toPath(), String.join("\n", lines) + "\n");
        return result;
    }

    @Test
    void testElementaryCycleEnvironmentMakesConformationAndDeadlockVacuous()
            throws DeserialisationException, URISyntaxException, IOException {

        File directory = FileUtils.createTempDirectory("verification-cache-test-");
        File circuitFile = new File(directory, "celement.circuit.work");
        copyResource("celement.circuit.work", circuitFile);

        Framework framework = Framework.getInstance();
        WorkspaceEntry we = framework.loadWork(circuitFile);
        Circuit circuit = WorkspaceUtils.getAs(we, Circuit.class);
        circuit.setEnvironmentFile(writeElementaryCycleEnvironment(circuit, directory));
        Assertions.assertTrue(CircuitVerificationGoals.CONFORMATION.isVacuousFor(we));
        Assertions.assertTrue(CircuitVerificationGoals.DEADLOCK_FREENESS.isVacuousFor(we));
        Assertions.assertFalse(CircuitVerificationGoals.OUTPUT_PERSISTENCY.isVacuousFor(we));

        disableTools();
        Assertions.assertTrue(new ConformationVerificationCommand().execute(we));
        Assertions.assertTrue(new DeadlockFreenessVerificationCommand().execute(we));
        // Output persistency is still checked by the tool
        Assertions.assertNull(new OutputPersistencyVerificationCommand().execute(we));
        Assertions.assertNull(new CombinedVerificationCommand().execute(we));

        // Free-running inputs withdraw the excitation of the C-element
        enableTools();
        Assertions.assertFalse(new CombinedVerificationCommand().execute(we));

        framework.closeWork(we);
    }

    @Test
    void testEnvironmentGatesMakeOutputPersistencyVacuous()
            throws DeserialisationException, URISyntaxException, IOException {

        File directory = FileUtils.createTempDirectory("verification-cache-test-");
        File circuitFile = new File(directory, "celement.circuit.work");
        copyResource("celement.circuit.work", circuitFile);
        copyResource("celement.stg.work", new File(directory, "celement.stg.work"));

        Framework framework = Framework.getInstance();
        WorkspaceEntry we = framework.loadWork(circuitFile);
        Circuit circuit = WorkspaceUtils.getAs(we, Circuit.class);
        circuit.getFunctionComponents().forEach(component -> component.setIsEnvironment(true));

        disableTools();
        Assertions.assertTrue(new OutputPersistencyVerificationCommand().execute(we));
        VerificationRecord record = new VerificationResultStore(we).getRecord(CircuitVerificationGoals.OUTPUT_PERSISTENCY);
        Assertions.assertEquals(VerificationResultStore.VACUOUS_TOOL, record.tool());
        // Other properties are still checked by the tool
        Assertions.assertNull(new CombinedVerificationCommand().execute(we));

        enableTools();
        Assertions.assertTrue(new CombinedVerificationCommand().execute(we));
        checkRecord(we, CircuitVerificationGoals.CONFORMATION, VerificationRecord.Outcome.PASS);
        checkRecord(we, CircuitVerificationGoals.DEADLOCK_FREENESS, VerificationRecord.Outcome.PASS);

        disableTools();
        Assertions.assertTrue(new CombinedVerificationCommand().execute(we));

        framework.closeWork(we);
    }

    @Test
    void testStuckGatesMakeOutputPersistencyVacuous()
            throws DeserialisationException, URISyntaxException, InvalidConnectionException {

        Framework framework = Framework.getInstance();
        WorkspaceEntry emptyWe = framework.createWork(new ModelEntry(new CircuitDescriptor(), new Circuit()), null);
        Assertions.assertFalse(CircuitVerificationGoals.OUTPUT_PERSISTENCY.isVacuousFor(emptyWe));
        framework.closeWork(emptyWe);

        WorkspaceEntry we = framework.loadWork(getResourceFile("celement.circuit.work"));
        VisualCircuit circuit = WorkspaceUtils.getAs(we, VisualCircuit.class);
        circuit.getMathModel().getFunctionComponents().forEach(component -> component.setIsEnvironment(true));
        VisualContact in1 = circuit.getVisualComponentByMathReference("in1", VisualContact.class);
        VisualFunctionComponent buffer = GateUtils.createBufferGate(circuit);
        VisualFunctionContact bufferInput = buffer.getFirstVisualInput();
        Assertions.assertFalse(CircuitVerificationGoals.OUTPUT_PERSISTENCY.isVacuousFor(we));

        circuit.connect(in1, bufferInput);
        Assertions.assertFalse(CircuitVerificationGoals.OUTPUT_PERSISTENCY.isVacuousFor(we));

        CircuitUtils.disconnectContact(circuit, bufferInput);
        VisualFunctionComponent constant = GateUtils.createConst1Gate(circuit);
        circuit.connect(constant.getGateOutput(), bufferInput);
        // Buffer is excited, as its output is initially low
        Assertions.assertFalse(CircuitVerificationGoals.OUTPUT_PERSISTENCY.isVacuousFor(we));

        buffer.getGateOutput().setInitToOne(true);
        Assertions.assertTrue(CircuitVerificationGoals.OUTPUT_PERSISTENCY.isVacuousFor(we));

        // Constant 0 keeps the output of AND gate low, whatever its other input does
        VisualFunctionComponent zero = GateUtils.createConst0Gate(circuit);
        VisualFunctionComponent andGate = GateUtils.createAndGate(circuit, 2);
        circuit.connect(zero.getGateOutput(), andGate.getVisualInputs().get(0));
        circuit.connect(in1, andGate.getVisualInputs().get(1));
        Assertions.assertTrue(CircuitVerificationGoals.OUTPUT_PERSISTENCY.isVacuousFor(we));

        // Feedback holds the output of AND gate low, whatever its other input does
        VisualFunctionComponent loopGate = GateUtils.createAndGate(circuit, 2);
        circuit.connect(loopGate.getGateOutput(), loopGate.getVisualInputs().get(0));
        circuit.connect(in1, loopGate.getVisualInputs().get(1));
        Assertions.assertTrue(CircuitVerificationGoals.OUTPUT_PERSISTENCY.isVacuousFor(we));

        // Tied data inputs keep the output of MUX high, whatever its select input does
        VisualFunctionComponent mux = GateUtils.createAndGate(circuit, 3);
        List<VisualContact> muxInputs = mux.getVisualInputs();
        Contact select = muxInputs.get(0).getReferencedComponent();
        Contact data0 = muxInputs.get(1).getReferencedComponent();
        Contact data1 = muxInputs.get(2).getReferencedComponent();
        mux.getGateOutput().setSetFunction(new Or(new And(new Not(select), data0), new And(select, data1)));
        mux.getGateOutput().setInitToOne(true);
        circuit.connect(in1, muxInputs.get(0));
        circuit.connect(constant.getGateOutput(), muxInputs.get(1));
        circuit.connect(constant.getGateOutput(), muxInputs.get(2));
        Assertions.assertTrue(CircuitVerificationGoals.OUTPUT_PERSISTENCY.isVacuousFor(we));

        // Reset tied to constant 0 keeps the output of generalised C-element high, whatever its set input does
        VisualFunctionComponent celement = GateUtils.createAndGate(circuit, 2);
        List<VisualContact> celementInputs = celement.getVisualInputs();
        celement.getGateOutput().setBothFunctions(celementInputs.get(0).getReferencedComponent(),
                celementInputs.get(1).getReferencedComponent());

        celement.getGateOutput().setInitToOne(true);
        circuit.connect(in1, celementInputs.get(0));
        circuit.connect(zero.getGateOutput(), celementInputs.get(1));
        Assertions.assertTrue(CircuitVerificationGoals.OUTPUT_PERSISTENCY.isVacuousFor(we));

        // Reset tied to constant 1 keeps low the output that has no set function
        VisualFunctionComponent resetGate = GateUtils.createAndGate(circuit, 1);
        resetGate.getGateOutput().setBothFunctions(null, resetGate.getFirstVisualInput().getReferencedComponent());
        circuit.connect(constant.getGateOutput(), resetGate.getFirstVisualInput());
        Assertions.assertTrue(CircuitVerificationGoals.OUTPUT_PERSISTENCY.isVacuousFor(we));

        framework.closeWork(we);
    }

    @Test
    void testAllVacuousGoalsAreReportedWithReasons()
            throws DeserialisationException, URISyntaxException, IOException {

        File directory = FileUtils.createTempDirectory("verification-cache-test-");
        File circuitFile = new File(directory, "celement.circuit.work");
        copyResource("celement.circuit.work", circuitFile);

        Framework framework = Framework.getInstance();
        WorkspaceEntry we = framework.loadWork(circuitFile);
        Circuit circuit = WorkspaceUtils.getAs(we, Circuit.class);
        circuit.setEnvironmentFile(writeElementaryCycleEnvironment(circuit, directory));
        circuit.getFunctionComponents().forEach(component -> component.setIsEnvironment(true));

        disableTools();
        Assertions.assertTrue(new CombinedVerificationCommand().execute(we));
        List<VerificationGoal> goals = CircuitVerificationGoals.getGoals(true, true, true, false);
        CachedVerification cachedVerification = CachedVerificationUtils.create(we, goals,
                CircuitVerificationGoals.getDependencies(we));

        Assertions.assertTrue(cachedVerification.prepare(true, null));
        String message = cachedVerification.getReusableMessage();
        for (VerificationGoal goal : goals) {
            Assertions.assertTrue(message.contains(goal.getTitle() + goal.getVacuitySuffix()), message);
        }
        Assertions.assertTrue(message.contains("(vacuously: free-running input in environment STG)"), message);

        framework.closeWork(we);
    }

}
