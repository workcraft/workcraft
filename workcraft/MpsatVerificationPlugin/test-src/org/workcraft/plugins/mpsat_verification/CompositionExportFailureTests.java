package org.workcraft.plugins.mpsat_verification;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.workcraft.Framework;
import org.workcraft.dom.Model;
import org.workcraft.exceptions.DeserialisationException;
import org.workcraft.exceptions.SerialisationException;
import org.workcraft.interop.Exporter;
import org.workcraft.interop.Format;
import org.workcraft.plugins.mpsat_verification.tasks.ConformationTask;
import org.workcraft.plugins.mpsat_verification.tasks.NwayConformationTask;
import org.workcraft.plugins.mpsat_verification.tasks.OutputDeterminacyTask;
import org.workcraft.plugins.mpsat_verification.tasks.RefinementTask;
import org.workcraft.plugins.mpsat_verification.tasks.VerificationChainOutput;
import org.workcraft.plugins.pcomp.PcompSettings;
import org.workcraft.plugins.petri.PetriModel;
import org.workcraft.plugins.stg.Stg;
import org.workcraft.plugins.stg.interop.StgExporter;
import org.workcraft.plugins.stg.interop.StgFormat;
import org.workcraft.plugins.stg.utils.StgUtils;
import org.workcraft.tasks.Result;
import org.workcraft.tasks.Task;
import org.workcraft.utils.BackendUtils;
import org.workcraft.utils.DesktopApi;
import org.workcraft.utils.PackageUtils;
import org.workcraft.utils.WorkUtils;
import org.workcraft.utils.WorkspaceUtils;
import org.workcraft.workspace.WorkspaceEntry;

import java.io.File;
import java.io.OutputStream;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

class CompositionExportFailureTests {

    private static final String STG_FILE_EXTENSION = StgFormat.getInstance().getExtension();
    private static final String DEV_STG_FILE_NAME = StgUtils.DEVICE_FILE_PREFIX + STG_FILE_EXTENSION;
    private static final String ENV_STG_FILE_NAME = StgUtils.ENVIRONMENT_FILE_PREFIX + STG_FILE_EXTENSION;
    private static final String MOD_SYS_STG_FILE_NAME = StgUtils.SYSTEM_FILE_PREFIX + StgUtils.MODIFIED_FILE_SUFFIX
            + STG_FILE_EXTENSION;

    private static final String COMPOSITION_SHADOW_STG_FILE_NAME = "composition-shadow" + STG_FILE_EXTENSION;

    private static String failingFileName;

    /**
     * Exports STG as the built-in exporter does, except for the file named by failingFileName.
     * Its format description sorts before that of the built-in STG exporter, so it is chosen first.
     */
    public static class FailingStgExporter implements Exporter {

        private static final Format FORMAT = new Format() {
            @Override
            public UUID getUuid() {
                return StgFormat.getInstance().getUuid();
            }

            @Override
            public String getName() {
                return StgFormat.getInstance().getName();
            }

            @Override
            public String getExtension() {
                return STG_FILE_EXTENSION;
            }

            @Override
            public String getDescription() {
                return "Failing " + StgFormat.getInstance().getDescription();
            }
        };

        @Override
        public Format getFormat() {
            return FORMAT;
        }

        @Override
        public boolean isCompatible(Model<?, ?> model) {
            return (failingFileName != null) && (model instanceof PetriModel);
        }

        @Override
        public void serialise(Model<?, ?> model, OutputStream out) throws SerialisationException {
            if (getCurrentFile().getName().equals(failingFileName)) {
                throw new SerialisationException("Export failure");
            }
            new StgExporter().serialise(model, out);
        }

    }

    @BeforeAll
    static void init() {
        final Framework framework = Framework.getInstance();
        framework.init();
        framework.getPluginManager().registerExporter(FailingStgExporter.class);
        PcompSettings.setCommand(BackendUtils.getTemplateToolPath("UnfoldingTools", "pcomp"));
    }

    @AfterEach
    void resetFailingFileName() {
        failingFileName = null;
    }

    @Test
    void testConformationExportFailure() throws DeserialisationException {
        WorkspaceEntry we = loadWork("dev.stg.work");
        File envFile = getFile("env.stg.work");
        assertExportFailure(new ConformationTask(we, envFile), ENV_STG_FILE_NAME);
        assertExportFailure(new ConformationTask(we, envFile), DEV_STG_FILE_NAME);
        assertCompositionExportFailure(new ConformationTask(we, envFile), MOD_SYS_STG_FILE_NAME);
    }

    @Test
    void testOutputDeterminacyExportFailure() throws DeserialisationException {
        WorkspaceEntry we = loadWork("vme.stg.work");
        assertExportFailure(new OutputDeterminacyTask(we), DEV_STG_FILE_NAME);
        assertExportFailure(new OutputDeterminacyTask(we), ENV_STG_FILE_NAME);
        assertCompositionExportFailure(new OutputDeterminacyTask(we), MOD_SYS_STG_FILE_NAME);
    }

    @Test
    void testRefinementExportFailure() throws DeserialisationException {
        WorkspaceEntry we = loadWork("mode_selector-csc.stg.work");
        File specificationFile = getFile("mode_selector.stg.work");
        assertExportFailure(createRefinementTask(we, specificationFile), "specification" + STG_FILE_EXTENSION);
        assertExportFailure(createRefinementTask(we, specificationFile), "implementation" + STG_FILE_EXTENSION);
        assertCompositionExportFailure(createRefinementTask(we, specificationFile), COMPOSITION_SHADOW_STG_FILE_NAME);
    }

    private RefinementTask createRefinementTask(WorkspaceEntry we, File specificationFile) {
        // The task modifies the implementation STG, so pass a clone as the command does (the work is shared
        // with other tests, as loading an open work returns it)
        Stg stg = WorkspaceUtils.getAs(WorkUtils.cloneModel(we.getModelEntry()), Stg.class);
        return new RefinementTask(we, stg, specificationFile, false, false, true);
    }

    @Test
    void testNwayConformationExportFailure() throws DeserialisationException {
        List<WorkspaceEntry> wes = Arrays.asList(loadWork("block1.stg.work"),
                loadWork("block2.stg.work"), loadWork("block3.stg.work"));

        assertExportFailure(new NwayConformationTask(wes, Collections.emptyMap()),
                wes.get(1).getTitle() + STG_FILE_EXTENSION);

        assertCompositionExportFailure(new NwayConformationTask(wes, Collections.emptyMap()),
                COMPOSITION_SHADOW_STG_FILE_NAME);
    }

    private void assertCompositionExportFailure(Task<VerificationChainOutput> task, String fileName) {
        // Composition runs pcomp, skipped on macOS as in the other backend tests
        Assumptions.assumeFalse(DesktopApi.getOs().isMac());
        assertExportFailure(task, fileName);
    }

    private void assertExportFailure(Task<VerificationChainOutput> task, String fileName) {
        failingFileName = fileName;
        Result<? extends VerificationChainOutput> result = Framework.getInstance().getTaskManager()
                .execute(task, "Composition export failure test");

        Assertions.assertTrue(result.isFailure());
        Result<?> exportResult = result.getPayload().getExportResult();
        Assertions.assertNotNull(exportResult);
        Assertions.assertTrue(exportResult.isFailure());
        Assertions.assertInstanceOf(SerialisationException.class, exportResult.getCause());
    }

    private WorkspaceEntry loadWork(String fileName) throws DeserialisationException {
        return Framework.getInstance().loadWork(getFile(fileName));
    }

    private File getFile(String fileName) {
        String resourcePath = PackageUtils.getPackagePath(getClass(), fileName);
        return new File(ClassLoader.getSystemClassLoader().getResource(resourcePath).getFile());
    }

}
