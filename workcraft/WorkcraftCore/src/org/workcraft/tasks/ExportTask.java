package org.workcraft.tasks;

import org.workcraft.dom.Model;
import org.workcraft.dom.math.MathModel;
import org.workcraft.dom.visual.VisualModel;
import org.workcraft.interop.Exporter;
import org.workcraft.utils.ExportUtils;
import org.workcraft.utils.LogUtils;

import java.io.File;

public class ExportTask implements Task<ExportOutput> {

    private final Exporter exporter;
    private final Model<?, ?> model;
    private final File file;
    private final boolean cancellable;

    public ExportTask(Exporter exporter, Model<?, ?> model, File file) {
        this(exporter, model, file, false);
    }

    /**
     * Only a cancellable export returns a CANCEL result: some tasks with an export step treat it as a failure.
     */
    public ExportTask(Exporter exporter, Model<?, ?> model, File file, boolean cancellable) {
        this.exporter = exporter;
        this.model = model;
        this.file = file;
        this.cancellable = cancellable;
    }

    @Override
    public Result<? extends ExportOutput> run(ProgressMonitor<? super ExportOutput> monitor) {
        LogUtils.logInfo(ExportUtils.getExportMessage(model, file));

        // Only a file created by this export is deleted on failure, an existing one is kept intact
        boolean isNewFile = !file.exists();
        boolean success = false;
        try {
            // For incompatible visual model try exporting its underlying math model.
            Model<?, ?> exportModel = model;
            if ((exportModel instanceof VisualModel visualModel) && !exporter.isCompatible(exportModel)) {
                MathModel mathModel = visualModel.getMathModel();
                if (exporter.isCompatible(mathModel)) {
                    exportModel = mathModel;
                } else {
                    String exporterName = exporter.getFormat().getName();
                    String modelName = visualModel.getDisplayName();
                    String text = "Exporter to " + exporterName + " format is not compatible with " + modelName + " model.";
                    // FIXME: Is it really necessary to nest the exceptions?
                    Exception nestedException = new Exception(new RuntimeException(text));
                    return new Result<>(nestedException);
                }
            }
            success = exporter.exportToFile(exportModel, file, () -> cancellable && monitor.isCancelRequested());
            if (!success) {
                return Result.cancel();
            }
        } catch (Throwable e) {
            return new Result<>(e);
        } finally {
            if (!success && isNewFile) {
                file.delete();
            }
        }

        return Result.success(new ExportOutput(file));
    }

}
