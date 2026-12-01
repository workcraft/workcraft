package org.workcraft.gui;

import org.workcraft.Framework;
import org.workcraft.gui.dialogs.ModalDialog;
import org.workcraft.gui.workspace.WorkspaceChooser;
import org.workcraft.utils.GuiUtils;
import org.workcraft.utils.SortUtils;
import org.workcraft.workspace.Workspace;
import org.workcraft.workspace.WorkspaceEntry;

import javax.swing.*;
import java.awt.*;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

public class SaveMultipleWorkDialog extends ModalDialog<Void> {

    private WorkspaceChooser chooser;

    public SaveMultipleWorkDialog(Window owner) {
        super(owner, "Save modified works", null);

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
        chooser = new WorkspaceChooser(WorkspaceEntry::isChanged);
        chooser.setBorder(GuiUtils.getTitledBorder("Select modified models to save:"));
        chooser.setFilterVisibility(false);

        JPanel result = super.createContentPanel();
        result.setLayout(new BorderLayout());
        result.add(chooser, BorderLayout.CENTER);
        return result;
    }

    public List<WorkspaceEntry> getCheckedWorks() {
        List<WorkspaceEntry> result = new ArrayList<>();
        Workspace workspace = Framework.getInstance().getWorkspace();

        // First, modified works that have a file (ordered by title)
        result.addAll(chooser.getCheckedWorks().stream()
                .filter(we -> hasFile(workspace, we))
                .sorted((we1, we2) -> SortUtils.compareNatural(we1.getTitle(), we2.getTitle()))
                .toList());

        // Then, modified works without a file (ordered by title)
        result.addAll(chooser.getCheckedWorks().stream()
                .filter(we -> !hasFile(workspace, we))
                .sorted((we1, we2) -> SortUtils.compareNatural(we1.getTitle(), we2.getTitle()))
                .toList());

        return result;
    }

    private static boolean hasFile(Workspace workspace, WorkspaceEntry we) {
        File file = workspace.getFile(we);
        return (file != null) && file.exists();
    }

}
