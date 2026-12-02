package org.workcraft.gui.panels;

import org.workcraft.Framework;
import org.workcraft.gui.workspace.Path;
import org.workcraft.utils.DialogUtils;
import org.workcraft.workspace.Workspace;
import org.workcraft.workspace.WorkspaceEntry;

import javax.swing.*;
import java.awt.*;
import java.io.File;

public class WorkspacePanel extends JPanel {

    private final WorkspaceView workspaceView;

    public WorkspacePanel() {
        super();
        workspaceView = new WorkspaceView();
        JScrollPane scrollPane = new JScrollPane();
        scrollPane.getVerticalScrollBar().setUnitIncrement(8);
        scrollPane.setViewportView(workspaceView);

        setLayout(new BorderLayout());
        this.add(scrollPane, BorderLayout.CENTER);
    }

    public static void linkDirectories() {
        JFileChooser fc = new JFileChooser();
        Framework framework = Framework.getInstance();
        fc.setCurrentDirectory(framework.getLastDirectory());
        fc.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        fc.setDialogTitle("Link directory");
        fc.setMultiSelectionEnabled(true);
        if (DialogUtils.showFileOpener(fc)) {
            Workspace workspace = framework.getWorkspace();
            for (File dir : fc.getSelectedFiles()) {
                // A directory inside or around a linked one may be linked too
                if (workspace.getMountPath(dir) != null) {
                    DialogUtils.showError("Directory '" + dir.getAbsolutePath() + "' is already linked.");
                    continue;
                }
                // Directories of the same name are linked under distinct names
                String name = dir.getName();
                Path<String> path = Path.root(name);
                for (int i = 2; workspace.getFile(path).exists(); i++) {
                    path = Path.root(name + " " + i);
                }
                workspace.addMount(path, dir, false);
            }
            framework.setLastDirectory(fc.getCurrentDirectory());
        }
    }

    public void refreshTitles() {
        workspaceView.refreshTitles();
    }

    public void setSelectedWork(WorkspaceEntry we) {
        workspaceView.setSelectedWork(we);
    }

}
