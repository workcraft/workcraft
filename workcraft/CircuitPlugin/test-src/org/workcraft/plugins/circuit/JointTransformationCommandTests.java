package org.workcraft.plugins.circuit;

import java.awt.geom.Point2D;
import java.net.URL;
import java.util.Collection;
import java.util.List;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.workcraft.Framework;
import org.workcraft.dom.visual.ConnectionHelper;
import org.workcraft.dom.visual.connections.VisualConnection;
import org.workcraft.exceptions.DeserialisationException;
import org.workcraft.exceptions.InvalidConnectionException;
import org.workcraft.plugins.circuit.commands.ContractJointTransformationCommand;
import org.workcraft.plugins.circuit.commands.DetachJointTransformationCommand;
import org.workcraft.plugins.circuit.commands.DissolveJointTransformationCommand;
import org.workcraft.plugins.circuit.utils.CircuitUtils;
import org.workcraft.utils.PackageUtils;
import org.workcraft.workspace.WorkspaceEntry;
import org.workcraft.utils.WorkspaceUtils;

class JointTransformationCommandTests {

    @BeforeAll
    static void init() {
        final Framework framework = Framework.getInstance();
        framework.init();
    }

    @Test
    void testVmeJointTransformationCommands() throws DeserialisationException {
        String workName = PackageUtils.getPackagePath(getClass(), "vme-tm.circuit.work");
        testJointTransformationCommands(workName, new String[] {"lds"});
    }

    private void testJointTransformationCommands(String workName, String[] portRefs)
            throws DeserialisationException {

        final Framework framework = Framework.getInstance();
        final ClassLoader classLoader = ClassLoader.getSystemClassLoader();
        URL url = classLoader.getResource(workName);

        WorkspaceEntry we = framework.loadWork(url.getFile());
        Circuit circuit = WorkspaceUtils.getAs(we, Circuit.class);

        int srcForkCount = countForks(circuit);

        DissolveJointTransformationCommand command = new DissolveJointTransformationCommand();
        command.execute(we);

        Assertions.assertEquals(0, circuit.getJoints().size());

        DetachJointTransformationCommand detachCommand = new DetachJointTransformationCommand();
        detachCommand.execute(we);

        Assertions.assertEquals(srcForkCount, circuit.getJoints().size());

        VisualCircuit visualCircuit = WorkspaceUtils.getAs(we, VisualCircuit.class);
        for (String portRef: portRefs) {
            VisualContact port = visualCircuit.getVisualComponentByMathReference(portRef, VisualContact.class);
            if (port != null) {
                visualCircuit.remove(port);
            }
        }

        int redundantJointCount = countRedundantJoints(circuit);

        ContractJointTransformationCommand contractCommand = new ContractJointTransformationCommand();
        contractCommand.execute(we);

        Assertions.assertEquals(srcForkCount, circuit.getJoints().size() + redundantJointCount);

        framework.closeWork(we);
    }

    @Test
    void dissolveJointWithBendAtDrivenPortTest() throws InvalidConnectionException {
        VisualCircuit circuit = new VisualCircuit(new Circuit());
        VisualContact driver = circuit.createFunctionComponent(null).createContact(Contact.IOType.OUTPUT);
        VisualContact port = circuit.getOrCreatePort("out", Contact.IOType.OUTPUT);
        port.setPosition(new Point2D.Double(10.0, 5.0));
        VisualJoint joint = circuit.createJoint(circuit.getRoot());
        joint.setPosition(new Point2D.Double(10.0, 0.0));
        VisualConnection connection = circuit.connect(driver, joint);
        ConnectionHelper.addControlPoints(connection, List.of(port.getRootSpacePosition()));
        circuit.connect(joint, port);
        new DissolveJointTransformationCommand().transformNode(circuit, joint);
        Assertions.assertEquals(List.of(), ConnectionHelper.getControlPoints(circuit.getConnection(driver, port)));
    }

    private int countForks(Circuit circuit) {
        int result = 0;
        for (FunctionComponent component: circuit.getFunctionComponents()) {
            for (FunctionContact contact: component.getFunctionOutputs()) {
                Collection<Contact> driven = CircuitUtils.findDriven(circuit, contact, false);
                if ((driven != null) && (driven.size() > 1)) {
                    result++;
                }
            }
        }
        for (Contact input: circuit.getInputPorts()) {
            Collection<Contact> driven = CircuitUtils.findDriven(circuit, input, false);
            if ((driven != null) && (driven.size() > 1)) {
                result++;
            }
        }
        return result;
    }


    private int countRedundantJoints(Circuit circuit) {
        int result = 0;
        for (Joint joint: circuit.getJoints()) {
            if ((circuit.getPreset(joint).size() < 2) && (circuit.getPostset(joint).size() < 2)) {
                result++;
            }
        }
        return result;
    }

}
