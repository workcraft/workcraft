package org.workcraft.commands;

import org.workcraft.Framework;
import org.workcraft.dom.visual.VisualModel;
import org.workcraft.tasks.BasicProgressMonitor;
import org.workcraft.tasks.ProgressMonitor;
import org.workcraft.utils.WorkspaceUtils;
import org.workcraft.workspace.WorkspaceEntry;

public abstract class AbstractLayoutCommand implements ScriptableCommand<Void> {

    public static final Section SECTION = new Section("Graph layout");

    @Override
    public final Section getSection() {
        return SECTION;
    }

    @Override
    public boolean isApplicableTo(WorkspaceEntry we) {
        return WorkspaceUtils.isApplicable(we, VisualModel.class);
    }

    @Override
    public final void run(WorkspaceEntry we) {
        // Layouts should run synchronously (blocking the editor) as they alter the
        // model, therefore execute method (of ScriptableCommand interface) is called.
        execute(we);
    }

    @Override
    public final Void execute(WorkspaceEntry we) {
        we.captureMemento();
        VisualModel model = WorkspaceUtils.getAs(we, VisualModel.class);
        boolean finished = false;
        try {
            finished = layout(model);
        } finally {
            if (finished) {
                we.saveMemento();
            } else {
                we.cancelMemento();
            }
        }
        final Framework framework = Framework.getInstance();
        if (framework.isInGuiMode()) {
            framework.getMainWindow().getCurrentEditor().zoomFit();
        }
        return null;
    }

    public final boolean layout(VisualModel model) {
        return layout(model, new BasicProgressMonitor<>());
    }

    /**
     * Lays out the model.
     *
     * @param monitor monitor of the task the layout is a part of, whose cancellation also cancels the layout
     * @return false if cancelled by the user, possibly with the model partly changed
     */
    public abstract boolean layout(VisualModel model, ProgressMonitor<?> monitor);

}
