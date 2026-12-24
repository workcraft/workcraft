package org.workcraft.plugins.petrify;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.workcraft.Framework;
import org.workcraft.exceptions.DeserialisationException;
import org.workcraft.exceptions.SerialisationException;
import org.workcraft.plugins.petrify.tasks.SynthesisTask;
import org.workcraft.plugins.petrify.tasks.TransformationTask;
import org.workcraft.plugins.petrify.tasks.WriteSgConversionTask;
import org.workcraft.plugins.stg.Stg;
import org.workcraft.plugins.stg.VisualStg;
import org.workcraft.tasks.BasicProgressMonitor;
import org.workcraft.tasks.Result;
import org.workcraft.tasks.Task;
import org.workcraft.utils.BackendUtils;
import org.workcraft.utils.DesktopApi;
import org.workcraft.utils.PackageUtils;
import org.workcraft.utils.WorkUtils;
import org.workcraft.utils.WorkspaceUtils;
import org.workcraft.workspace.ModelEntry;
import org.workcraft.workspace.WorkspaceEntry;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.List;

class IsolatedPlaceTests {

    private static final String PLACE_REF = "isolated";

    @TempDir
    private File directory;

    private WorkspaceEntry we;

    @BeforeAll
    static void skipOnMac() {
        Assumptions.assumeFalse(DesktopApi.getOs().isMac());
    }

    @BeforeAll
    static void init() {
        Framework.getInstance().init();
        PetrifySettings.setCommand(BackendUtils.getTemplateToolPath("PetrifyTools", "petrify"));
    }

    @BeforeEach
    void createWorkWithIsolatedPlace() throws DeserialisationException {
        Framework framework = Framework.getInstance();
        String workName = PackageUtils.getPackagePath(getClass(), "buffer-compact.stg.work");
        String path = ClassLoader.getSystemClassLoader().getResource(workName).getFile();
        // Other test classes share the loaded work
        ModelEntry me = WorkUtils.cloneModel(framework.loadWork(path).getModelEntry());
        VisualStg visualStg = (VisualStg) me.getVisualModel();
        visualStg.createVisualPlace(PLACE_REF).getReferencedComponent().setTokens(2);
        we = framework.createWork(me, "isolated-place");
    }

    @Test
    void testSaveDuringSynthesis() throws IOException, DeserialisationException {
        testSaveDuringTask(new SynthesisTask(we, List.of("-cg"), List.of(), false));
    }

    @Test
    void testSaveDuringTransformation() throws IOException, DeserialisationException {
        testSaveDuringTask(new TransformationTask(we, List.of("-dead"), List.of()));
    }

    @Test
    void testSaveDuringFstConversion() throws IOException, DeserialisationException {
        testSaveDuringTask(new WriteSgConversionTask(we, false));
    }

    private <T> void testSaveDuringTask(Task<T> task) throws IOException, DeserialisationException {
        File file = new File(directory, "saved.stg.work");
        // Cancel requests are polled while the tool is running
        Result<? extends T> result = task.run(new BasicProgressMonitor<>() {
            @Override
            public boolean isCancelRequested() {
                if (!file.exists()) {
                    save(file);
                }
                return false;
            }
        });

        Assertions.assertTrue(result.isSuccess());
        try (InputStream is = Files.newInputStream(file.toPath())) {
            Stg savedStg = (Stg) WorkUtils.loadModel(is).getMathModel();
            Assertions.assertNotNull(savedStg.getNodeByReference(PLACE_REF));
        }
        Assertions.assertNotNull(WorkspaceUtils.getAs(we, Stg.class).getNodeByReference(PLACE_REF));
        Assertions.assertFalse(we.isChanged());
    }

    private void save(File file) {
        try {
            Framework.getInstance().saveWork(we, file);
        } catch (SerialisationException e) {
            throw new RuntimeException(e);
        }
    }

}
