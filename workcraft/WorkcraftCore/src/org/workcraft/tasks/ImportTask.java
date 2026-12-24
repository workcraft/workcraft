package org.workcraft.tasks;

import org.workcraft.Framework;
import org.workcraft.exceptions.DeserialisationException;
import org.workcraft.exceptions.OperationCancelledException;
import org.workcraft.interop.Importer;
import org.workcraft.plugins.builtin.settings.EditorCommonSettings;
import org.workcraft.utils.FileUtils;
import org.workcraft.utils.LayoutUtils;
import org.workcraft.workspace.ModelEntry;

import java.io.File;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Imports a model with its dependencies and lays them out, so they are ready to open. No works are created and no
 * work files are saved, so nothing is left behind if the import is cancelled.
 */
public class ImportTask implements Task<ImportOutput> {

    private static final long CANCEL_POLL_MS = 100;

    // Importers and the import context directory are shared, so only one import can run at a time
    private static final ReentrantLock IMPORT_LOCK = new ReentrantLock(true);

    private final Importer importer;
    private final File file;

    public ImportTask(Importer importer, File file) {
        this.importer = importer;
        this.file = file;
    }

    @Override
    public Result<? extends ImportOutput> run(ProgressMonitor<? super ImportOutput> monitor) {
        try {
            while (!IMPORT_LOCK.tryLock(CANCEL_POLL_MS, TimeUnit.MILLISECONDS)) {
                checkCancelled(monitor);
            }
        } catch (InterruptedException | OperationCancelledException e) {
            return Result.cancel();
        }
        try {
            checkCancelled(monitor);
            ModelEntry me = importModel();
            return Result.success(layoutWithDependencies(me, monitor));
        } catch (OperationCancelledException e) {
            return Result.cancel();
        } catch (Throwable e) {
            // Parsers may also throw errors, e.g. on unexpected characters
            return Result.exception(e);
        } finally {
            IMPORT_LOCK.unlock();
        }
    }

    private static void checkCancelled(ProgressMonitor<?> monitor) throws OperationCancelledException {
        if (monitor.isCancelRequested()) {
            throw new OperationCancelledException();
        }
    }

    private ModelEntry importModel() throws DeserialisationException, OperationCancelledException {
        Framework framework = Framework.getInstance();
        // If context directory is undefined, then set it to that of imported file
        if (framework.getImportContextDirectory() == null) {
            framework.setImportContextDirectory(FileUtils.getFileDirectory(file));
        }
        try {
            ModelEntry me = importer.importFromFile(file, null);
            // Set model title, if empty
            String title = me.getMathModel().getTitle();
            if ((title == null) || title.isEmpty()) {
                me.getMathModel().setTitle(FileUtils.getFileNameWithoutExtension(file));
            }
            return me;
        } finally {
            // Reset context directory for future imports
            framework.setImportContextDirectory(null);
        }
    }

    private ImportOutput layoutWithDependencies(ModelEntry me, ProgressMonitor<?> monitor)
            throws OperationCancelledException {

        Map<File, ModelEntry> dependencies = me.getDependencies();
        ImportOutput result = layout(me, true, monitor);
        int count = 1;
        for (Map.Entry<File, ModelEntry> entry : dependencies.entrySet()) {
            monitor.progressUpdate((double) count++ / (dependencies.size() + 1));
            ModelEntry dependency = layout(entry.getValue(), false, monitor).modelEntry();
            result.modelEntry().addDependency(entry.getKey(), dependency);
        }
        return result;
    }

    private ImportOutput layout(ModelEntry me, boolean toOpen, ProgressMonitor<?> monitor)
            throws OperationCancelledException {

        checkCancelled(monitor);
        // A model that is not going to be opened needs no layout
        ModelEntry result = EditorCommonSettings.getOpenNonvisual()
                ? Framework.getInstance().createVisualIfAbsent(me) : me;

        if (result == me) {
            return new ImportOutput(me, me.isVisual());
        }
        result.setDesiredName(me.getDesiredName());
        boolean hasLayout = LayoutUtils.attemptLayoutOrCancel(result.getVisualModel(), toOpen, monitor);
        return new ImportOutput(result, hasLayout);
    }

}
