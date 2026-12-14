package org.workcraft.plugins.circuit;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.workcraft.Framework;
import org.workcraft.dom.visual.connections.VisualConnection;
import org.workcraft.exceptions.ArgumentException;
import org.workcraft.exceptions.InvalidConnectionException;
import org.workcraft.formula.Not;
import org.workcraft.plugins.circuit.commands.ToggleBubbleTransformationCommand;

class ZeroDelayConsistencySupervisorTests {

    @BeforeAll
    static void init() {
        final Framework framework = Framework.getInstance();
        framework.init();
    }

    private static VisualFunctionComponent createGate(VisualCircuit circuit, boolean inverting) {
        VisualFunctionComponent gate = circuit.createFunctionComponent(null);
        VisualFunctionContact input = gate.createContact(Contact.IOType.INPUT);
        VisualFunctionContact output = gate.createContact(Contact.IOType.OUTPUT);
        Contact variable = input.getReferencedComponent();
        output.setSetFunction(inverting ? new Not(variable) : variable);
        return gate;
    }

    private static void connectGates(VisualCircuit circuit, VisualFunctionComponent from, VisualFunctionComponent to)
            throws InvalidConnectionException {

        circuit.connect(from.getGateOutput(), to.getFirstVisualInput());
    }

    private static void assertZeroDelayRejected(FunctionComponent component) {
        Assertions.assertThrows(ArgumentException.class, () -> component.setIsZeroDelay(true));
        Assertions.assertFalse(component.getIsZeroDelay());
    }

    @Test
    void testRejectNonBufferOrInverter() {
        VisualCircuit circuit = new VisualCircuit(new Circuit());
        VisualFunctionComponent gate = createGate(circuit, false);
        gate.createContact(Contact.IOType.INPUT);

        assertZeroDelayRejected(gate.getReferencedComponent());
    }

    @Test
    void testRejectSelfLoop() throws InvalidConnectionException {
        VisualCircuit circuit = new VisualCircuit(new Circuit());
        VisualFunctionComponent gate = createGate(circuit, true);
        connectGates(circuit, gate, gate);

        assertZeroDelayRejected(gate.getReferencedComponent());
    }

    @Test
    void testRejectAdjacentZeroDelay() throws InvalidConnectionException {
        VisualCircuit circuit = new VisualCircuit(new Circuit());
        VisualFunctionComponent first = createGate(circuit, false);
        VisualFunctionComponent second = createGate(circuit, false);
        connectGates(circuit, first, second);
        first.getReferencedComponent().setIsZeroDelay(true);

        assertZeroDelayRejected(second.getReferencedComponent());
    }

    @Test
    void testRejectDrivenBlackbox() throws InvalidConnectionException {
        VisualCircuit circuit = new VisualCircuit(new Circuit());
        VisualFunctionComponent gate = createGate(circuit, false);
        VisualFunctionComponent blackbox = circuit.createFunctionComponent(null);
        VisualFunctionContact blackboxInput = blackbox.createContact(Contact.IOType.INPUT);
        circuit.connect(gate.getGateOutput(), blackboxInput);

        assertZeroDelayRejected(gate.getReferencedComponent());
    }

    @Test
    void testRejectDrivenOutputPort() throws InvalidConnectionException {
        VisualCircuit circuit = new VisualCircuit(new Circuit());
        VisualFunctionComponent gate = createGate(circuit, false);
        circuit.connect(gate.getGateOutput(), circuit.getOrCreatePort("out", Contact.IOType.OUTPUT));

        assertZeroDelayRejected(gate.getReferencedComponent());
    }

    @Test
    void testRejectFork() throws InvalidConnectionException {
        VisualCircuit circuit = new VisualCircuit(new Circuit());
        VisualFunctionComponent gate = createGate(circuit, false);
        connectGates(circuit, gate, createGate(circuit, false));
        connectGates(circuit, gate, createGate(circuit, false));

        assertZeroDelayRejected(gate.getReferencedComponent());
    }

    @Test
    void testAcceptClearsForcedInitAndPathBreaker() throws InvalidConnectionException {
        VisualCircuit circuit = new VisualCircuit(new Circuit());
        VisualFunctionContact inPort = circuit.getOrCreatePort("in", Contact.IOType.INPUT);
        inPort.setInitToOne(true);
        VisualFunctionComponent gate = createGate(circuit, false);
        circuit.connect(inPort, gate.getFirstVisualInput());
        connectGates(circuit, gate, createGate(circuit, false));
        FunctionContact output = gate.getReferencedComponent().getGateOutput();
        output.setForcedInit(true);
        output.setPathBreaker(true);

        gate.getReferencedComponent().setIsZeroDelay(true);

        Assertions.assertTrue(gate.getReferencedComponent().getIsZeroDelay());
        Assertions.assertFalse(output.getForcedInit());
        Assertions.assertFalse(output.getPathBreaker());
        Assertions.assertTrue(output.getInitToOne());
    }

    @Test
    void testDriverInitToOneUpdatesZeroDelayOutput() throws InvalidConnectionException {
        VisualCircuit circuit = new VisualCircuit(new Circuit());
        VisualFunctionContact inPort = circuit.getOrCreatePort("in", Contact.IOType.INPUT);
        VisualFunctionComponent gate = createGate(circuit, true);
        circuit.connect(inPort, gate.getFirstVisualInput());
        connectGates(circuit, gate, createGate(circuit, false));
        FunctionContact output = gate.getReferencedComponent().getGateOutput();
        gate.getReferencedComponent().setIsZeroDelay(true);
        Assertions.assertTrue(output.getInitToOne());

        inPort.setInitToOne(true);
        Assertions.assertFalse(output.getInitToOne());

        inPort.setInitToOne(false);
        Assertions.assertTrue(output.getInitToOne());
    }

    @Test
    void testConnectionChangeUpdatesZeroDelayOutput() throws InvalidConnectionException {
        VisualCircuit circuit = new VisualCircuit(new Circuit());
        VisualFunctionComponent gate = createGate(circuit, true);
        connectGates(circuit, gate, createGate(circuit, false));
        FunctionContact output = gate.getReferencedComponent().getGateOutput();
        gate.getReferencedComponent().setIsZeroDelay(true);
        Assertions.assertTrue(output.getInitToOne());

        VisualFunctionContact inPort = circuit.getOrCreatePort("in", Contact.IOType.INPUT);
        inPort.setInitToOne(true);
        VisualConnection connection = circuit.connect(inPort, gate.getFirstVisualInput());
        Assertions.assertFalse(output.getInitToOne());

        circuit.remove(connection);
        Assertions.assertTrue(output.getInitToOne());
    }

    @Test
    void testConnectionThroughJointUpdatesZeroDelayOutput() throws InvalidConnectionException {
        VisualCircuit circuit = new VisualCircuit(new Circuit());
        VisualFunctionComponent gate = createGate(circuit, true);
        FunctionContact output = gate.getReferencedComponent().getGateOutput();
        gate.getReferencedComponent().setIsZeroDelay(true);
        VisualJoint joint = circuit.createJoint(circuit.getRoot());

        // Nothing drives the joint yet
        circuit.connect(joint, gate.getFirstVisualInput());
        Assertions.assertTrue(output.getInitToOne());

        VisualFunctionContact inPort = circuit.getOrCreatePort("in", Contact.IOType.INPUT);
        inPort.setInitToOne(true);
        circuit.connect(inPort, joint);
        Assertions.assertFalse(output.getInitToOne());

        // Removing the joint also removes both its connections
        circuit.remove(joint);
        Assertions.assertTrue(output.getInitToOne());
    }

    @Test
    void testExtraOutputDropsZeroDelay() throws InvalidConnectionException {
        VisualCircuit circuit = new VisualCircuit(new Circuit());
        VisualFunctionComponent gate = createGate(circuit, true);
        FunctionContact output = gate.getReferencedComponent().getGateOutput();
        gate.getReferencedComponent().setIsZeroDelay(true);
        Assertions.assertTrue(output.getInitToOne());

        // The supervisor may see the new function before zero delay is turned off, with no gate output to update
        VisualFunctionContact extraOutput = gate.createContact(Contact.IOType.OUTPUT);
        extraOutput.setSetFunction(gate.getFirstVisualInput().getReferencedComponent());
        Assertions.assertFalse(gate.getReferencedComponent().getIsZeroDelay());

        VisualFunctionContact inPort = circuit.getOrCreatePort("in", Contact.IOType.INPUT);
        inPort.setInitToOne(true);
        circuit.connect(inPort, gate.getFirstVisualInput());
        Assertions.assertTrue(output.getInitToOne());
    }

    @Test
    void testToggleBubbleUpdatesZeroDelayOutput() throws InvalidConnectionException {
        VisualCircuit circuit = new VisualCircuit(new Circuit());
        VisualFunctionContact inPort = circuit.getOrCreatePort("in", Contact.IOType.INPUT);
        VisualFunctionComponent gate = createGate(circuit, true);
        circuit.connect(inPort, gate.getFirstVisualInput());
        FunctionContact output = gate.getReferencedComponent().getGateOutput();
        gate.getReferencedComponent().setIsZeroDelay(true);
        Assertions.assertTrue(output.getInitToOne());

        ToggleBubbleTransformationCommand command = new ToggleBubbleTransformationCommand();
        command.transformNode(circuit, gate.getFirstVisualInput());
        Assertions.assertTrue(gate.getReferencedComponent().isBuffer());
        Assertions.assertFalse(output.getInitToOne());

        command.transformNode(circuit, gate.getGateOutput());
        Assertions.assertTrue(gate.getReferencedComponent().isInverter());
        Assertions.assertTrue(output.getInitToOne());
    }

    @Test
    void testTurnOffZeroDelay() throws InvalidConnectionException {
        VisualCircuit circuit = new VisualCircuit(new Circuit());
        VisualFunctionComponent gate = createGate(circuit, false);
        connectGates(circuit, gate, createGate(circuit, false));
        FunctionComponent component = gate.getReferencedComponent();
        component.setIsZeroDelay(true);

        component.setIsZeroDelay(false);

        Assertions.assertFalse(component.getIsZeroDelay());
    }

    @Test
    void testAvoidInitClearsForcedInit() {
        VisualCircuit circuit = new VisualCircuit(new Circuit());
        VisualFunctionComponent gate = createGate(circuit, false);
        FunctionContact output = gate.getReferencedComponent().getGateOutput();
        output.setForcedInit(true);

        gate.getReferencedComponent().setAvoidInit(false);
        Assertions.assertTrue(output.getForcedInit());

        gate.getReferencedComponent().setAvoidInit(true);
        Assertions.assertFalse(output.getForcedInit());
    }

}
