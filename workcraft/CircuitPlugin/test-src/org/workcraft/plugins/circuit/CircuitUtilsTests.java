package org.workcraft.plugins.circuit;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.workcraft.Framework;
import org.workcraft.exceptions.DeserialisationException;
import org.workcraft.exceptions.InvalidConnectionException;
import org.workcraft.plugins.circuit.utils.CircuitUtils;
import org.workcraft.plugins.stg.Stg;
import org.workcraft.plugins.stg.StgDescriptor;
import org.workcraft.utils.PackageUtils;
import org.workcraft.workspace.ModelEntry;
import org.workcraft.workspace.WorkspaceEntry;

import java.io.File;
import java.net.URL;

class CircuitUtilsTests {

    private static final class Fixture {
        private final VisualCircuit visualCircuit = new VisualCircuit(new Circuit());
        private final VisualFunctionComponent component = visualCircuit.createFunctionComponent(null);
        private final Contact input;
        private final Contact driver;
        private Contact output;

        private Fixture(boolean connectOutput) throws InvalidConnectionException {
            VisualContact inPort = visualCircuit.getOrCreatePort("in", Contact.IOType.INPUT);
            visualCircuit.connect(inPort, component, null);
            input = inPort.getReferencedComponent();
            VisualContact outPin = component.createContact(Contact.IOType.OUTPUT);
            driver = outPin.getReferencedComponent();
            if (connectOutput) {
                VisualContact outPort = visualCircuit.getOrCreatePort("out", Contact.IOType.OUTPUT);
                visualCircuit.connect(outPin, outPort);
                output = outPort.getReferencedComponent();
            }
        }

        private Circuit getCircuit() {
            return visualCircuit.getMathModel();
        }
    }

    @BeforeAll
    static void init() {
        final Framework framework = Framework.getInstance();
        framework.init();
    }

    @Test
    void testFindSignalOfDriverWithOutputPort() throws InvalidConnectionException {
        Fixture fixture = new Fixture(true);

        Assertions.assertSame(fixture.output,
                CircuitUtils.findSignal(fixture.getCircuit(), fixture.driver, false));

        Assertions.assertSame(fixture.output,
                CircuitUtils.findSignal(fixture.getCircuit(), fixture.output, false));
    }

    @Test
    void testFindSignalOfDriverWithoutOutputPort() throws InvalidConnectionException {
        Fixture fixture = new Fixture(false);

        Assertions.assertSame(fixture.driver,
                CircuitUtils.findSignal(fixture.getCircuit(), fixture.driver, false));
    }

    @Test
    void testFindSignalOfInputPort() throws InvalidConnectionException {
        Fixture fixture = new Fixture(false);

        Assertions.assertSame(fixture.input,
                CircuitUtils.findSignal(fixture.getCircuit(), fixture.input, false));
    }

    @Test
    void testFindSignalKeepsOutputPortInitialState() throws InvalidConnectionException {
        Fixture fixture = new Fixture(true);
        fixture.driver.setInitToOne(true);
        Assertions.assertFalse(fixture.output.getInitToOne());

        CircuitUtils.findSignal(fixture.getCircuit(), fixture.driver, false);

        Assertions.assertFalse(fixture.output.getInitToOne());
    }

    @Test
    void testFindInitToOneFromDriver() throws InvalidConnectionException {
        Fixture fixture = new Fixture(true);
        fixture.driver.setInitToOne(true);

        Assertions.assertTrue(CircuitUtils.findInitToOneFromDriver(fixture.getCircuit(), fixture.output));
        Assertions.assertTrue(CircuitUtils.findInitToOneFromDriver(fixture.getCircuit(), fixture.driver));

        fixture.driver.setInitToOne(false);

        Assertions.assertFalse(CircuitUtils.findInitToOneFromDriver(fixture.getCircuit(), fixture.output));
    }

    @Test
    void testFindInitToOneFromDriverOfDisconnectedPort() throws InvalidConnectionException {
        Fixture fixture = new Fixture(true);
        fixture.driver.setInitToOne(true);
        fixture.output.setInitToOne(true);
        fixture.visualCircuit.remove(fixture.visualCircuit.getConnections(
                fixture.visualCircuit.getVisualComponent(fixture.output, VisualContact.class)).iterator().next());

        // Nothing drives the port, so the stored state is ignored
        Assertions.assertFalse(CircuitUtils.findInitToOneFromDriver(fixture.getCircuit(), fixture.output));
    }

    @Test
    void testSetEnvironmentToSavedStg() throws DeserialisationException {
        Framework framework = Framework.getInstance();
        String workName = PackageUtils.getPackagePath(getClass(), "celement.stg.work");
        URL url = ClassLoader.getSystemClassLoader().getResource(workName);
        WorkspaceEntry stgWe = framework.loadWork(url.getFile());
        VisualCircuit visualCircuit = new VisualCircuit(new Circuit());
        CircuitUtils.setTitleAndEnvironment(visualCircuit, stgWe);
        File stgFile = framework.getWorkspace().getFile(stgWe);
        framework.closeWork(stgWe);
        Assertions.assertEquals(stgFile.getAbsoluteFile(), visualCircuit.getMathModel().getEnvironmentFile());
    }

    @Test
    void testSetEnvironmentToUnsavedStg() {
        Framework framework = Framework.getInstance();
        WorkspaceEntry stgWe = framework.createWork(new ModelEntry(new StgDescriptor(), new Stg()), "unsaved");
        VisualCircuit visualCircuit = new VisualCircuit(new Circuit());
        CircuitUtils.setTitleAndEnvironment(visualCircuit, stgWe);
        framework.closeWork(stgWe);
        Assertions.assertNull(visualCircuit.getMathModel().getEnvironmentFile());
    }

}
