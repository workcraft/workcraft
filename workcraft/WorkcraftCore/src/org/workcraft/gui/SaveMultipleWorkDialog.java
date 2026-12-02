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

        int changedCount = 0;
        int nonWritableCount = 0;
        Workspace workspace = Framework.getInstance().getWorkspace();
        for (WorkspaceEntry we : workspace.getWorks()) {
            if (we.isChanged()) {
                changedCount++;
                // Same check as for the mark, so the count matches the marked works
                if (we.isNotWritable()) {
                    chooser.setToolTip(we, "Not a writable file '" + workspace.getFile(we).getPath() + "'");
                    nonWritableCount++;
                }
            }
        }

        JPanel result = super.createContentPanel();
        result.setLayout(new BorderLayout());
        if (nonWritableCount > 0) {
            String mark = "'" + WorkspaceEntry.getHtmlNotWritableMark() + "'";
            String message;
            if (nonWritableCount == changedCount) {
                message = "None of the " + nonWritableCount + " modified files can be written; "
                        + "untick them to discard their changes.";
            } else if (nonWritableCount == 1) {
                message = "1 file cannot be written and is marked with " + mark + " below; "
                        + "untick it to discard its changes.";
            } else {
                message = nonWritableCount + " files cannot be written and are marked with " + mark + " below; "
                        + "untick them to discard their changes.";
            }

            Icon icon = UIManager.getIcon("OptionPane.warningIcon");
            JLabel warningLabel = new JLabel("<html>" + message + "</html>", icon, SwingConstants.LEADING);
            warningLabel.setBorder(GuiUtils.getEmptyBorder());
            result.add(warningLabel, BorderLayout.NORTH);
        }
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
