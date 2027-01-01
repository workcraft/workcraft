package org.workcraft.commands;

import org.workcraft.dom.math.AbstractMathModel;
import org.workcraft.utils.DialogUtils;
import org.workcraft.utils.WorkspaceUtils;
import org.workcraft.workspace.WorkspaceEntry;

public abstract class AbstractStatisticsCommand implements ScriptableCommand<String> {

    public static final Section SECTION = new Section("Statistics");

    @Override
    public final Section getSection() {
        return SECTION;
    }

    @Override
    public boolean isApplicableTo(WorkspaceEntry we) {
        return WorkspaceUtils.isApplicable(we, AbstractMathModel.class);
    }

    @Override
    public void run(WorkspaceEntry we) {
        execute(we);
    }

    @Override
    public final String execute(WorkspaceEntry we) {
        String result = getStatistics(we);
        showStatistics(result);
        return result;
    }

    protected void showStatistics(String text) {
        DialogUtils.showInfo(text, "Statistics");
    }

    public abstract String getStatistics(WorkspaceEntry we);

}
