package org.workcraft.gui.panels;

import org.workcraft.Framework;
import org.workcraft.exceptions.OperationCancelledException;
import org.workcraft.gui.workspace.Path;
import org.workcraft.utils.DialogUtils;
import org.workcraft.utils.FileUtils;
import org.workcraft.workspace.FileFilters;
import org.workcraft.workspace.WorkspaceEntry;

import javax.swing.*;
import java.awt.*;
import java.io.File;

public class WorkspacePanel extends JPanel {

    private static final String DIALOG_SAVE_WORKSPACE_AS = "Save workspace as...";

    private final WorkspaceWorkList workList;

    public WorkspacePanel() {
        super();
        workList = new WorkspaceWorkList();
        JScrollPane scrollPane = new JScrollPane();
        scrollPane.getVerticalScrollBar().setUnitIncrement(8);
        scrollPane.setViewportView(workList);

        setLayout(new BorderLayout());
        this.add(scrollPane, BorderLayout.CENTER);
    }

    public void addToWorkspace(Path<String> path) {
        JFileChooser fc = new JFileChooser();
        Framework framework = Framework.getInstance();
        fc.setCurrentDirectory(framework.getLastDirectory());
        fc.setFileSelectionMode(JFileChooser.FILES_AND_DIRECTORIES);
        fc.setDialogTitle("Link to workspace");
        fc.setMultiSelectionEnabled(true);
        fc.addChoosableFileFilter(FileFilters.DOCUMENT_FILES);
        fc.setFileFilter(fc.getAcceptAllFileFilter());
        if (DialogUtils.showFileOpener(fc)) {
            for (File file : fc.getSelectedFiles()) {
                Path<String> pathName = Path.append(path, file.getName());
                framework.getWorkspace().addMount(pathName, file, false);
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
        workList.refresh();
    }

    public void setSelectedWork(WorkspaceEntry we) {
        workList.setSelectedWork(we);
    }

    public void pauseUpdates() {
        // The works list coalesces its updates; to be removed with the pause API
    }

    public void resumeUpdates() {
        // The works list coalesces its updates; to be removed with the pause API
    }

}
