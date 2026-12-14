package org.workcraft.plugins.circuit;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.workcraft.Framework;
import org.workcraft.dom.Container;
import org.workcraft.dom.visual.VisualGroup;
import org.workcraft.dom.visual.VisualPage;
import org.workcraft.exceptions.InvalidConnectionException;
import org.workcraft.plugins.circuit.tools.CircuitSimulationTool;
import org.workcraft.workspace.ModelEntry;
import org.workcraft.workspace.WorkspaceEntry;

class SimulationToolTests {

    @BeforeAll
    static void init() {
        Framework.getInstance().init();
    }

    // Buffer in the container driven by an input port, so that its output is excited if the port is high
    private void createBuffer(VisualCircuit circuit, Container container, String portName, boolean portLevel)
            throws InvalidConnectionException {

        VisualFunctionComponent buffer = circuit.createFunctionComponent(container);
        VisualFunctionContact input = buffer.createContact(Contact.IOType.INPUT);
        VisualFunctionContact output = buffer.createContact(Contact.IOType.OUTPUT);
        output.setSetFunction(input.getReferencedComponent());
        VisualFunctionContact port = circuit.getOrCreatePort(portName, Contact.IOType.INPUT);
        port.setInitToOne(portLevel);
        circuit.connect(port, input);
    }

    private CircuitSimulationTool createTool(VisualCircuit circuit) {
        WorkspaceEntry we = Framework.getInstance().createWork(new ModelEntry(new CircuitDescriptor(), circuit), null);
        CircuitSimulationTool tool = new CircuitSimulationTool();
        tool.generateUnderlyingModel(we);
        return tool;
    }

    @Test
    void testPageExcitation() throws InvalidConnectionException {
        VisualCircuit circuit = new VisualCircuit(new Circuit());
        VisualPage excitedPage = circuit.createVisualPage(circuit.getRoot());
        createBuffer(circuit, excitedPage, "in1", true);
        VisualPage notExcitedPage = circuit.createVisualPage(circuit.getRoot());
        createBuffer(circuit, notExcitedPage, "in2", false);
        CircuitSimulationTool tool = createTool(circuit);

        Assertions.assertTrue(tool.isContainerExcited(circuit, excitedPage));
        Assertions.assertFalse(tool.isContainerExcited(circuit, notExcitedPage));
    }

    @Test
    void testGroupExcitation() throws InvalidConnectionException {
        VisualCircuit circuit = new VisualCircuit(new Circuit());
        VisualGroup excitedGroup = new VisualGroup();
        circuit.getRoot().add(excitedGroup);
        createBuffer(circuit, excitedGroup, "in1", true);
        VisualGroup notExcitedGroup = new VisualGroup();
        circuit.getRoot().add(notExcitedGroup);
        createBuffer(circuit, notExcitedGroup, "in2", false);
        CircuitSimulationTool tool = createTool(circuit);

        Assertions.assertTrue(tool.isContainerExcited(circuit, excitedGroup));
        Assertions.assertFalse(tool.isContainerExcited(circuit, notExcitedGroup));
    }

    @Test
    void testNestedPageExcitation() throws InvalidConnectionException {
        VisualCircuit circuit = new VisualCircuit(new Circuit());
        VisualPage outerPage = circuit.createVisualPage(circuit.getRoot());
        VisualPage innerPage = circuit.createVisualPage(outerPage);
        createBuffer(circuit, innerPage, "in", true);
        CircuitSimulationTool tool = createTool(circuit);

        Assertions.assertTrue(tool.isContainerExcited(circuit, innerPage));
        Assertions.assertTrue(tool.isContainerExcited(circuit, outerPage));
    }

    @Test
    void testExcitationIsCached() throws InvalidConnectionException {
        VisualCircuit circuit = new VisualCircuit(new Circuit());
        VisualPage page = circuit.createVisualPage(circuit.getRoot());
        createBuffer(circuit, page, "in", true);
        CircuitSimulationTool tool = createTool(circuit);

        Assertions.assertTrue(tool.isContainerExcited(circuit, page));

        tool.getUnderlyingModel().getPlaces().forEach(place -> place.setTokens(0));
        Assertions.assertTrue(tool.getEnabledUnderlyingNodes().isEmpty());

        // The cached result is returned until it is cleared by a step or reset
        Assertions.assertTrue(tool.isContainerExcited(circuit, page));
    }

}
