package org.workcraft.gui.panels;

import org.workcraft.Framework;
import org.workcraft.commands.Command;
import org.workcraft.gui.MainWindow;
import org.workcraft.gui.Menu;
import org.workcraft.plugins.PluginManager;
import org.workcraft.utils.CommandUtils;
import org.workcraft.workspace.*;

import javax.swing.*;
import java.io.File;
import java.util.HashMap;
import java.util.List;

// Menu items for works and files, shared by the context menus of the Workspace panel
public final class WorkspacePopupProvider {

    private WorkspacePopupProvider() {
    }

    static void addFileMenuItems(File file, JPopupMenu popup) {
        if (file.exists()) {
            Framework framework = Framework.getInstance();
            MainWindow mainWindow = framework.getMainWindow();
            if (FileFilters.isWorkFile(file)) {
                final JMenuItem miOpen = new JMenuItem("Open");
                miOpen.addActionListener(event -> mainWindow.openWork(file));
                popup.add(miOpen);
            }

            HashMap<JMenuItem, FileHandler> handlers = new HashMap<>();
            PluginManager pm = framework.getPluginManager();
            for (FileHandler fileHandler : pm.getSortedFileHandlers()) {
                if (fileHandler.accept(file)) {
                    JMenuItem mi = new JMenuItem(fileHandler.getDisplayName());
                    handlers.put(mi, fileHandler);
                    mi.addActionListener(event -> handlers.get(event.getSource()).execute(file));
                    popup.add(mi);
                }
            }
        }
    }

    static void addWorkMenuItems(WorkspaceEntry we, JPopupMenu popup) {
        ModelEntry me = we.getModelEntry();
        String displayName = me.getModel().getDisplayName();
        String title = me.getModel().getTitle();
        JLabel label = new JLabel(displayName + ' ' + (title.isEmpty() ? "" : ("'" + title + "'")));
        popup.add(label);
        popup.addSeparator();

        MainWindow mainWindow = Framework.getInstance().getMainWindow();
        JMenuItem miOpenEditor = new JMenuItem("Open editor");
        miOpenEditor.addActionListener(event -> mainWindow.getOrCreateEditor(we));
        popup.add(miOpenEditor);

        JMenuItem miSave = new JMenuItem("Save");
        miSave.addActionListener(event -> mainWindow.saveWork(we));
        popup.add(miSave);

        JMenuItem miSaveAs = new JMenuItem("Save as...");
        miSaveAs.addActionListener(event -> mainWindow.saveWorkAs(we));
        popup.add(miSaveAs);

        JMenuItem miClose = new JMenuItem("Close");
        miClose.addActionListener(event -> mainWindow.closeEditor(we));
        popup.add(miClose);

        JMenu mnExport = new JMenu("Export");
        mnExport.setEnabled(false);
        Menu.addExporters(mnExport, we);
        popup.add(mnExport);
    }

    static void addCommandMenus(WorkspaceEntry we, JPopupMenu popup) {
        List<Command> applicableVisibleCommands = CommandUtils.getApplicableVisibleCommands(we);
        List<String> orderedCategoryNames = CommandUtils.getOrderedCategoryNames(applicableVisibleCommands);
        if (!orderedCategoryNames.isEmpty()) {
            popup.addSeparator();
        }
        for (String categoryName : orderedCategoryNames) {
            JMenu menu = CommandUtils.createCommandsMenu(categoryName, applicableVisibleCommands);
            popup.add(menu);
        }
    }

}
