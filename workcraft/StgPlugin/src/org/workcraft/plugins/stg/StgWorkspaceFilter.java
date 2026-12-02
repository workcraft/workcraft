package org.workcraft.plugins.stg;

import org.workcraft.utils.WorkspaceUtils;
import org.workcraft.workspace.WorkspaceEntry;

import java.util.function.Predicate;

public class StgWorkspaceFilter implements Predicate<WorkspaceEntry> {

    @Override
    public boolean test(WorkspaceEntry we) {
        return WorkspaceUtils.isApplicable(we, StgModel.class);
    }

}
