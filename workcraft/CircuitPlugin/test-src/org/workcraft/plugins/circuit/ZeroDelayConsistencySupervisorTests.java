package org.workcraft.plugins.circuit;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.workcraft.Framework;
import org.workcraft.exceptions.ArgumentException;
import org.workcraft.exceptions.InvalidConnectionException;
import org.workcraft.formula.Not;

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
        // The output keeps its stored state, which differs from its driver
        Assertions.assertFalse(output.getInitToOne());
    }

    @Test
    void testDriverInitToOneKeepsZeroDelayOutput() throws InvalidConnectionException {
        VisualCircuit circuit = new VisualCircuit(new Circuit());
        VisualFunctionContact inPort = circuit.getOrCreatePort("in", Contact.IOType.INPUT);
        VisualFunctionComponent gate = createGate(circuit, true);
        circuit.connect(inPort, gate.getFirstVisualInput());
        connectGates(circuit, gate, createGate(circuit, false));
        FunctionContact output = gate.getReferencedComponent().getGateOutput();
        output.setInitToOne(true);
        gate.getReferencedComponent().setIsZeroDelay(true);

        inPort.setInitToOne(true);

        // The inverter output stays high although its driver is now high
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
