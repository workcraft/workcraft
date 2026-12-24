package org.workcraft.plugins.circuit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.workcraft.Framework;
import org.workcraft.dom.visual.VisualComponent;
import org.workcraft.exceptions.DeserialisationException;
import org.workcraft.exceptions.SerialisationException;
import org.workcraft.interop.Format;
import org.workcraft.interop.Importer;
import org.workcraft.plugins.builtin.settings.EditorCommonSettings;
import org.workcraft.plugins.circuit.interop.VerilogFormat;
import org.workcraft.plugins.circuit.interop.VerilogImporter;
import org.workcraft.tasks.BasicProgressMonitor;
import org.workcraft.tasks.ImportOutput;
import org.workcraft.tasks.ImportTask;
import org.workcraft.tasks.ProgressMonitor;
import org.workcraft.tasks.Result;
import org.workcraft.tasks.TaskMonitor;
import org.workcraft.utils.BackendUtils;
import org.workcraft.utils.FileUtils;
import org.workcraft.utils.Hierarchy;
import org.workcraft.utils.PackageUtils;
import org.workcraft.utils.WorkUtils;
import org.workcraft.workspace.ModelEntry;
import org.workcraft.workspace.WorkspaceEntry;

import java.awt.geom.Point2D;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.stream.Collectors;

class ImportTaskTests {

    private static final Set<String> MODULE_FILE_NAMES = Set.of("CHARGE.ckt.work", "CYCLE.ckt.work",
            "CYCLE_CTRL.sch.work", "CHARGE_CTRL.sch.work", "WAIT2.ckt.work");

    private static final boolean OPEN_NONVISUAL = EditorCommonSettings.getOpenNonvisual();
    private static final int LARGE_MODEL_SIZE = EditorCommonSettings.getLargeModelSize();

    private static class CancelMonitor extends BasicProgressMonitor<ImportOutput> {
        private volatile boolean cancelled = false;

        @Override
        public boolean isCancelRequested() {
            return cancelled;
        }
    }

    /**
     * Importer of a circuit without a title.
     */
    private static class StubImporter implements Importer {
        private File contextDirectory = null;

        @Override
        public Format getFormat() {
            return VerilogFormat.DEFAULT;
        }

        @Override
        public ModelEntry deserialise(InputStream in, String serialisedUserData) {
            contextDirectory = Framework.getInstance().getImportContextDirectory();
            return new ModelEntry(new CircuitDescriptor(), new Circuit());
        }
    }

    private final File directory = FileUtils.createTempDirectory("import-");

    @BeforeAll
    static void init() {
        Framework.getInstance().init();
        CircuitSettings.setGateLibrary(BackendUtils.getTemplateLibraryPath("workcraft.lib"));
    }

    @AfterEach
    void restoreSettings() {
        EditorCommonSettings.setOpenNonvisual(OPEN_NONVISUAL);
        EditorCommonSettings.setLargeModelSize(LARGE_MODEL_SIZE);
    }

    @Test
    void hierarchyIsReadyToOpenButNotSavedTest() throws IOException {
        int workCount = Framework.getInstance().getWorkspace().getWorks().size();
        Result<? extends ImportOutput> result = importHierarchy(new BasicProgressMonitor<>());
        Assertions.assertTrue(result.isSuccess());

        Assertions.assertTrue(result.getPayload().toOpen());
        ModelEntry me = result.getPayload().modelEntry();
        Assertions.assertEquals("CTRL.sch.work", me.getDesiredName());
        Assertions.assertTrue(isLaidOut(me));
        Assertions.assertEquals(MODULE_FILE_NAMES,
                me.getDependencies().keySet().stream().map(File::getName).collect(Collectors.toSet()));

        Assertions.assertTrue(me.getDependencies().values().stream().allMatch(ImportTaskTests::isLaidOut));
        Assertions.assertEquals(Set.of("hier.v"), getFileNames());
        Assertions.assertEquals(workCount, Framework.getInstance().getWorkspace().getWorks().size());
    }

    @Test
    void cancelBeforeImportTest() throws IOException {
        StubImporter importer = new StubImporter();
        CancelMonitor monitor = new CancelMonitor();
        monitor.cancelled = true;
        Assertions.assertTrue(new ImportTask(importer, writeFile("empty.v", "")).run(monitor).isCancel());
        Assertions.assertNull(importer.contextDirectory);
    }

    @Test
    void cancelDuringImportTest() throws IOException {
        CancelMonitor monitor = new CancelMonitor();
        Importer importer = new StubImporter() {
            @Override
            public ModelEntry deserialise(InputStream in, String serialisedUserData) {
                monitor.cancelled = true;
                return super.deserialise(in, serialisedUserData);
            }
        };

        // Without a layout only the import itself can notice the cancellation
        EditorCommonSettings.setOpenNonvisual(false);
        Assertions.assertTrue(new ImportTask(importer, writeFile("empty.v", "")).run(monitor).isCancel());
    }

    @Test
    void visualModelKeepsLayoutTest() throws IOException, DeserialisationException {
        String name = PackageUtils.getPackagePath(getClass(), "vme-tm.circuit.work");
        ModelEntry visualMe = WorkUtils.loadModel(new File(ClassLoader.getSystemClassLoader().getResource(name).getFile()));
        List<Point2D> positions = getPositions(visualMe);
        Importer importer = new StubImporter() {
            @Override
            public ModelEntry deserialise(InputStream in, String serialisedUserData) {
                return visualMe;
            }
        };

        ImportTask task = new ImportTask(importer, writeFile("empty.v", ""));
        ImportOutput output = task.run(new BasicProgressMonitor<>()).getPayload();
        Assertions.assertSame(visualMe, output.modelEntry());
        Assertions.assertTrue(output.toOpen());
        Assertions.assertEquals(positions, getPositions(visualMe));
    }

    @Test
    void cancelBetweenModulesTest() throws IOException {
        CancelMonitor monitor = new CancelMonitor() {
            @Override
            public void progressUpdate(double completion) {
                super.cancelled = true;
            }
        };

        Assertions.assertTrue(importHierarchy(monitor).isCancel());
        Assertions.assertEquals(Set.of("hier.v"), getFileNames());
    }

    @Test
    void cancelDuringLayoutTest() throws IOException {
        CancelMonitor monitor = new CancelMonitor();
        TaskMonitor observer = new TaskMonitor() {
            @Override
            public <T> ProgressMonitor<T> taskStarting(String description) {
                // Import is cancelled after its last own check, so only the layout can notice it
                monitor.cancelled = true;
                return new BasicProgressMonitor<>();
            }
        };

        File file = writeFile("and.v", "module TOP (a, b, z); input a, b; output z; AND2 U1 (.O(z), .A(a), .B(b)); endmodule");
        Framework.getInstance().getTaskManager().addObserver(observer);
        try {
            Assertions.assertTrue(new ImportTask(new VerilogImporter(), file).run(monitor).isCancel());
        } finally {
            Framework.getInstance().getTaskManager().removeObserver(observer);
        }
    }

    @Test
    void largeModelIsNotOpenedTest() throws IOException {
        EditorCommonSettings.setLargeModelSize(0);
        // The question is answered with "Without editor" when there is no GUI
        ImportOutput output = importHierarchy(new BasicProgressMonitor<>()).getPayload();
        Assertions.assertFalse(output.toOpen());
        Assertions.assertFalse(isLaidOut(output.modelEntry()));
        Assertions.assertEquals(MODULE_FILE_NAMES.size(), output.modelEntry().getDependencies().size());
    }

    @Test
    void cancelWhileWaitingForAnotherImportTest() throws IOException, InterruptedException {
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        Importer blockingImporter = new StubImporter() {
            @Override
            public ModelEntry deserialise(InputStream in, String serialisedUserData) {
                started.countDown();
                try {
                    release.await();
                } catch (InterruptedException e) {
                    throw new IllegalStateException(e);
                }
                return super.deserialise(in, serialisedUserData);
            }
        };

        File file = writeFile("empty.v", "");
        Thread thread = new Thread(() -> new ImportTask(blockingImporter, file).run(new BasicProgressMonitor<>()));
        thread.start();
        started.await();
        try {
            StubImporter importer = new StubImporter();
            CancelMonitor monitor = new CancelMonitor();
            monitor.cancelled = true;
            Assertions.assertTrue(new ImportTask(importer, file).run(monitor).isCancel());
            Assertions.assertNull(importer.contextDirectory);
        } finally {
            release.countDown();
            thread.join();
        }
    }

    @Test
    void invalidFileTest() throws IOException {
        File syntaxErrorFile = writeFile("syntax.v", "module TOP (");
        Result<?> result = new ImportTask(new VerilogImporter(), syntaxErrorFile).run(new BasicProgressMonitor<>());
        Assertions.assertTrue(result.isFailure());
        Assertions.assertInstanceOf(DeserialisationException.class, result.getCause());

        // The next import is not blocked by the failed one
        Assertions.assertTrue(importHierarchy(new BasicProgressMonitor<>()).isSuccess());
    }

    @Test
    void errorInImporterTest() throws IOException {
        Importer importer = new StubImporter() {
            @Override
            public ModelEntry deserialise(InputStream in, String serialisedUserData) {
                throw new AssertionError("lexical error");
            }
        };

        Result<?> result = new ImportTask(importer, writeFile("empty.v", "")).run(new BasicProgressMonitor<>());
        Assertions.assertEquals("lexical error", result.getCause().getMessage());
    }

    @Test
    void titleAndContextDirectoryTest() throws IOException {
        StubImporter importer = new StubImporter();
        File file = writeFile("empty.v", "");
        ModelEntry me = new ImportTask(importer, file).run(new BasicProgressMonitor<>()).getPayload().modelEntry();
        Assertions.assertEquals("empty", me.getMathModel().getTitle());
        Assertions.assertEquals(directory.getAbsoluteFile(), importer.contextDirectory.getAbsoluteFile());
        Assertions.assertNull(Framework.getInstance().getImportContextDirectory());
    }

    @Test
    void noLayoutIfNotOpenedTest() throws IOException {
        EditorCommonSettings.setOpenNonvisual(false);
        ImportOutput output = importHierarchy(new BasicProgressMonitor<>()).getPayload();
        Assertions.assertFalse(output.modelEntry().isVisual());
        Assertions.assertFalse(output.toOpen());
    }

    @Test
    void failedSaveOfModuleTest() {
        ModelEntry me = createModelEntry("top");
        // A directory in place of the file makes saving fail
        File badFile = FileUtils.createDirectory(directory, "bad.work", false);
        File goodFile = new File(directory, "good.work");
        me.addDependency(badFile, createModelEntry("bad"));
        me.addDependency(goodFile, createModelEntry("good"));
        Framework.getInstance().saveDependencies(me);
        Assertions.assertTrue(badFile.isDirectory());
        Assertions.assertTrue(goodFile.isFile());
        Assertions.assertTrue(me.getDependencies().isEmpty());
        Assertions.assertNull(Framework.getInstance().getWorkspace().getWork(goodFile));
    }

    @Test
    void loadedWorkOfOverwrittenFileIsReplacedTest() throws SerialisationException, DeserialisationException {
        Framework framework = Framework.getInstance();
        File file = new File(directory, "module.work");
        WorkUtils.saveModel(framework.createVisualIfAbsent(createModelEntry("old")), List.of(), file);
        WorkspaceEntry oldWe = framework.loadWork(file);
        oldWe.setChanged(true);

        ModelEntry me = createModelEntry("top");
        me.addDependency(file, createModelEntry("new"));
        framework.saveDependencies(me);
        WorkspaceEntry newWe = framework.getWorkspace().getWork(file);
        Assertions.assertEquals("new", newWe.getModelEntry().getMathModel().getTitle());
        Assertions.assertFalse(newWe.isChanged());
        Assertions.assertFalse(framework.getWorkspace().getWorks().contains(oldWe));
        framework.closeWork(newWe);
    }

    private static ModelEntry createModelEntry(String title) {
        Circuit circuit = new Circuit();
        circuit.setTitle(title);
        return new ModelEntry(new CircuitDescriptor(), circuit);
    }

    private Result<? extends ImportOutput> importHierarchy(ProgressMonitor<ImportOutput> monitor) throws IOException {
        String name = PackageUtils.getPackagePath(getClass(), "hier_buck_control.v");
        String text = FileUtils.readAllText(new File(ClassLoader.getSystemClassLoader().getResource(name).getFile()));
        return new ImportTask(new VerilogImporter(), writeFile("hier.v", text)).run(monitor);
    }

    private File writeFile(String name, String text) throws IOException {
        File file = new File(directory, name);
        FileUtils.writeAllText(file, text);
        return file;
    }

    private Set<String> getFileNames() {
        return FileUtils.getDirectoryFiles(directory).stream().map(File::getName).collect(Collectors.toSet());
    }

    private static boolean isLaidOut(ModelEntry me) {
        return me.isVisual() && getPositions(me).stream().distinct().count() > 1;
    }

    private static List<Point2D> getPositions(ModelEntry me) {
        return Hierarchy.getDescendantsOfType(me.getVisualModel().getRoot(), VisualComponent.class)
                .stream().map(VisualComponent::getPosition).toList();
    }

}
