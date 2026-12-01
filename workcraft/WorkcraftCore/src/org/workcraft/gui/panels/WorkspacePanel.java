package org.workcraft.gui.panels;

import org.workcraft.Framework;
import org.workcraft.exceptions.OperationCancelledException;
import org.workcraft.gui.workspace.Path;
import org.workcraft.utils.DialogUtils;
import org.workcraft.utils.FileUtils;
import org.workcraft.workspace.FileFilters;
import org.workcraft.workspace.Workspace;
import org.workcraft.workspace.WorkspaceEntry;

import javax.swing.*;
import java.awt.*;
import java.io.File;

public class WorkspacePanel extends JPanel {

    private static final String DIALOG_SAVE_WORKSPACE_AS = "Save workspace as...";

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

    public void saveWorkspace() {
        Framework framework = Framework.getInstance();
        if (!framework.getWorkspace().isTemporary()) {
            framework.getWorkspace().save();
        } else {
            saveWorkspaceAs();
        }
    }

    public void saveWorkspaceAs() {
        try {
            File file = chooseValidFileOrCancel();
            Framework framework = Framework.getInstance();
            framework.getWorkspace().saveAs(file);
            framework.setLastDirectory(FileUtils.getFileDirectory(file));
        } catch (OperationCancelledException ignored) {
            // Operation cancelled by the user
        }
    }

    private File chooseValidFileOrCancel() throws OperationCancelledException {
        JFileChooser fc = new JFileChooser();
        Framework framework = Framework.getInstance();
        if (framework.getWorkspace().isTemporary()) {
            fc.setCurrentDirectory(framework.getLastDirectory());
        } else {
            fc.setCurrentDirectory(framework.getWorkspace().getWorkspaceFile());
        }

        fc.setDialogTitle(DIALOG_SAVE_WORKSPACE_AS);
        fc.setFileFilter(FileFilters.WORKSPACE_FILES);
        while (DialogUtils.showFileSaver(fc)) {
            String path = fc.getSelectedFile().getPath();
            if (!path.endsWith(FileFilters.WORKSPACE_EXTENSION)) {
                path += FileFilters.WORKSPACE_EXTENSION;
            }
            File file = new File(path);
            if (!file.exists()) {
                return file;
            }

            if (DialogUtils.showConfirmWarning("The file '" + file.getName() + "' already exists",
                    ".\n\nDo you want to overwrite it?", DIALOG_SAVE_WORKSPACE_AS, false)) {

                return file;
            }
        }
        throw new OperationCancelledException();
    }

    public void refresh() {
        workspaceView.refresh();
    }

    public void refreshTitles() {
        workspaceView.refreshTitles();
    }

    public void setSelectedWork(WorkspaceEntry we) {
        workspaceView.setSelectedWork(we);
    }

    public void pauseUpdates() {
        // The view coalesces its updates; to be removed with the pause API
    }

    public void resumeUpdates() {
        // The view coalesces its updates; to be removed with the pause API
    }

}
