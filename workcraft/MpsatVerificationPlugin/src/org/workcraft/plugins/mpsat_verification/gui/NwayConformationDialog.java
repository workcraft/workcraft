package org.workcraft.plugins.mpsat_verification.gui;

import org.workcraft.Framework;
import org.workcraft.gui.dialogs.ModalDialog;
import org.workcraft.gui.workspace.WorkspaceChooser;
import org.workcraft.plugins.stg.StgWorkspaceFilter;
import org.workcraft.utils.GuiUtils;
import org.workcraft.workspace.Workspace;
import org.workcraft.workspace.WorkspaceEntry;

import javax.swing.*;
import java.awt.*;
import java.util.List;

public class NwayConformationDialog extends ModalDialog<Void> {

    private WorkspaceChooser chooser;

    public NwayConformationDialog(Window owner) {
        super(owner, "N-way conformation", null);

        // Check all works in the workspace
        Workspace workspace = Framework.getInstance().getWorkspace();
        for (WorkspaceEntry we : workspace.getWorks()) {
            chooser.setChecked(we, true);
        }
        // Set minimal size before reducing to screen dimension
        setMinimumSize(new Dimension(300, 300));
        GuiUtils.reduceToScreen(this, 0.5f, 0.5f);
    }

    @Override
    public JPanel createContentPanel() {
        chooser = new WorkspaceChooser(new StgWorkspaceFilter());
        chooser.setBorder(GuiUtils.getTitledBorder("Source STGs"));

        JPanel result = super.createContentPanel();
        result.setLayout(new BorderLayout());
        result.add(chooser, BorderLayout.CENTER);
        return result;
    }

    public List<WorkspaceEntry> getSourceWorks() {
        return chooser.getCheckedWorks();
    }

}
