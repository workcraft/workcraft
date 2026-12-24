package org.workcraft.plugins.circuit;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.workcraft.Framework;
import org.workcraft.dom.visual.VisualTransformableNode;
import org.workcraft.dom.visual.connections.ControlPoint;
import org.workcraft.exceptions.DeserialisationException;
import org.workcraft.exceptions.LayoutException;
import org.workcraft.plugins.builtin.settings.EditorCommonSettings;
import org.workcraft.plugins.circuit.commands.CircuitLayoutCommand;
import org.workcraft.plugins.circuit.commands.CircuitLayoutPlacementCommand;
import org.workcraft.plugins.circuit.commands.CircuitLayoutRoutingCommand;
import org.workcraft.tasks.BasicProgressMonitor;
import org.workcraft.tasks.ProgressMonitor;
import org.workcraft.tasks.TaskManager;
import org.workcraft.tasks.TaskMonitor;
import org.workcraft.utils.BackendUtils;
import org.workcraft.utils.Hierarchy;
import org.workcraft.utils.LayoutUtils;
import org.workcraft.utils.PackageUtils;
import org.workcraft.utils.WorkspaceUtils;
import org.workcraft.workspace.WorkspaceEntry;

import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;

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
        String workName = PackageUtils.getPackagePath(getClass(), "vme-tm.circuit.work");
        return Framework.getInstance().loadWork(ClassLoader.getSystemClassLoader().getResource(workName).getFile());
    }

    private static int getBendCount(WorkspaceEntry we) {
        VisualCircuit circuit = WorkspaceUtils.getAs(we, VisualCircuit.class);
        return Hierarchy.getDescendantsOfType(circuit.getRoot(), ControlPoint.class).size();
    }

    private static List<String> getGeometry(WorkspaceEntry we) {
        VisualCircuit circuit = WorkspaceUtils.getAs(we, VisualCircuit.class);
        List<String> result = new ArrayList<>();
        for (VisualTransformableNode node
                : Hierarchy.getDescendantsOfType(circuit.getRoot(), VisualTransformableNode.class)) {

            result.add(node.getClass().getSimpleName() + ' ' + node.getPosition());
        }
        Collections.sort(result);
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
