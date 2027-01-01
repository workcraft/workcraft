package org.workcraft.plugins.circuit;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.workcraft.Framework;
import org.workcraft.exceptions.DeserialisationException;
import org.workcraft.exceptions.InvalidConnectionException;
import org.workcraft.plugins.circuit.commands.*;
import org.workcraft.plugins.circuit.genlib.GenlibUtils;
import org.workcraft.plugins.circuit.genlib.LibraryManager;
import org.workcraft.utils.BackendUtils;
import org.workcraft.utils.PackageUtils;
import org.workcraft.workspace.ModelEntry;
import org.workcraft.workspace.WorkspaceEntry;
import org.workcraft.utils.WorkspaceUtils;

import java.net.URL;

class ResetCommandTests {

    @BeforeAll
    static void init() {
        final Framework framework = Framework.getInstance();
        framework.init();
        CircuitSettings.setGateLibrary(BackendUtils.getTemplateLibraryPath("workcraft.lib"));
    }

    @Test
    void testCycleTmResetCommands() throws DeserialisationException {
        String workName = PackageUtils.getPackagePath(getClass(), "cycle-tm.circuit.work");
        testResetCommands(workName, 2, -1, -1, 0, 2, 1, true, true);
    }

    @Test
    void testChargeTmResetCommands() throws DeserialisationException {
        String workName = PackageUtils.getPackagePath(getClass(), "charge-tm.circuit.work");
        testResetCommands(workName, 5, 5, 7, 7, 7, 6, false, true);
    }

    @Test
    void testConstResetCommands() throws DeserialisationException {
        String workName = PackageUtils.getPackagePath(getClass(), "const.circuit.work");
        testResetCommands(workName, 0, -1, 0, 0, 0, 0, false, true);
    }

    @Test
    void testExcitedResetCommands() throws DeserialisationException {
        String workName = PackageUtils.getPackagePath(getClass(), "excited.circuit.work");
        testResetCommands(workName, 0, 3, -1, 3, 4, 4, true, true);
    }

    @Test
    void testResetAfterSequentialGate() throws InvalidConnectionException {
        String initLowMappingRules = CircuitSettings.getInitLowMappingRules();
        String initHighMappingRules = CircuitSettings.getInitHighMappingRules();
        // Without a resettable replacement of C2 the reset is inserted into a gate after it
        CircuitSettings.setInitLowMappingRules("");
        CircuitSettings.setInitHighMappingRules("");
        try {
            // Different inputs: the C-element holds its state
            testResetAfterSequentialGate(true, false, true, true);
            testResetAfterSequentialGate(true, false, false, false);
            // Same inputs: they define the state
            testResetAfterSequentialGate(true, true, false, true);
            testResetAfterSequentialGate(false, false, true, false);
        } finally {
            CircuitSettings.setInitLowMappingRules(initLowMappingRules);
            CircuitSettings.setInitHighMappingRules(initHighMappingRules);
        }
    }

    private void testResetAfterSequentialGate(boolean firstInput, boolean secondInput, boolean initToOne,
            boolean expectedInitToOne) throws InvalidConnectionException {

        VisualCircuit circuit = new VisualCircuit(new Circuit());
        VisualFunctionComponent gate = circuit.createFunctionComponent(null);
        GenlibUtils.instantiateGate(LibraryManager.getLibrary().get("C2"), circuit, gate);
        boolean inputInitToOne = firstInput;
        for (VisualContact input : gate.getVisualInputs()) {
            VisualFunctionContact port = circuit.getOrCreatePort("in_" + input.getName(), Contact.IOType.INPUT);
            port.setInitToOne(inputInitToOne);
            inputInitToOne = secondInput;
            circuit.connect(port, input);
        }
        VisualFunctionContact output = gate.getGateOutput();
        output.setInitToOne(initToOne);
        output.setForcedInit(true);
        circuit.connect(output, circuit.getOrCreatePort("out", Contact.IOType.OUTPUT));

        Framework framework = Framework.getInstance();
        WorkspaceEntry we = framework.createWork(new ModelEntry(new CircuitDescriptor(), circuit), "sequential");
        new ResetActiveHighInsertionCommand().execute(we);

        Assertions.assertFalse(output.getForcedInit());
        Assertions.assertEquals("C2", gate.getReferencedComponent().getModule());
        Assertions.assertEquals(expectedInitToOne, output.getInitToOne());
        framework.closeWork(we);
    }

    private void testResetCommands(String workName, int initNum, int inputNum, int problematicNum,
            int autoDiscardNum, int autoAppendNum, int finalNum, boolean activeLow, boolean pass)
            throws DeserialisationException {

        final Framework framework = Framework.getInstance();
        final ClassLoader classLoader = ClassLoader.getSystemClassLoader();
        URL url = classLoader.getResource(workName);
        WorkspaceEntry we = framework.loadWork(url.getFile());

        if (initNum >= 0) {
            Assertions.assertEquals(initNum, getForcedInitCount(we));
        }

        new ForcedInitClearAllTagCommand().execute(we);
        Assertions.assertEquals(0, getForcedInitCount(we));

        if (inputNum >= 0) {
            new ForcedInitInputPortsTagCommand().execute(we);
            Assertions.assertEquals(inputNum, getForcedInitCount(we));
        }

        if (problematicNum >= 0) {
            new ForcedInitProblematicPinsTagCommand().execute(we);
            Assertions.assertEquals(problematicNum, getForcedInitCount(we));
        }

        if (autoDiscardNum >= 0) {
            new ForcedInitAutoDiscardTagCommand().execute(we);
            Assertions.assertEquals(autoDiscardNum, getForcedInitCount(we));
        }

        if (autoAppendNum >= 0) {
            new ForcedInitAutoAppendTagCommand().execute(we);
            Assertions.assertEquals(autoAppendNum, getForcedInitCount(we));
        }

        if (finalNum >= 0) {
            if (activeLow) {
                new ResetActiveLowInsertionCommand().execute(we);
            } else {
                new ResetActiveHighInsertionCommand().execute(we);
            }
            Assertions.assertEquals(finalNum, getForcedInitCount(we));
        }

        Assertions.assertEquals(pass, new ResetVerificationCommand().execute(we));

        framework.closeWork(we);
    }

    private int getForcedInitCount(WorkspaceEntry we) {
        int result = 0;
        Circuit circuit = WorkspaceUtils.getAs(we, Circuit.class);
        for (FunctionContact contact : circuit.getFunctionContacts()) {
            if (contact.isForcedDriver()) {
                result++;
            }
        }
        return result;
    }

}
