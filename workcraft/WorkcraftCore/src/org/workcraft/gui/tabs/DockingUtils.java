package org.workcraft.gui.tabs;

import org.flexdock.docking.Dockable;
import org.flexdock.docking.DockingConstants;
import org.flexdock.docking.DockingManager;
import org.flexdock.docking.DockingPort;
import org.workcraft.Framework;
import org.workcraft.gui.MainWindow;
import org.workcraft.gui.editor.GraphEditorPanel;

import javax.swing.*;
import java.awt.*;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

public class DockingUtils {

    public static PanelDockable createPlaceholderDockable(JComponent component, String title, DockingPort port) {
        PanelDockable result = new PanelDockable(new ContentPanel(title, component, 0), title);
        DockingManager.registerDockable(result);
        DockingManager.dock(result, port, DockingConstants.CENTER_REGION);
        return result;
    }

    public static EditorPanelDockable createEditorDockable(GraphEditorPanel editorPanel,
            String title, Dockable neighbour, String persistentID) {

        EditorPanelDockable result = new EditorPanelDockable(editorPanel, title, persistentID);
        DockingManager.registerDockable(result);
        DockingManager.dock(result, neighbour, DockingConstants.CENTER_REGION);
        return result;
    }

    public static UtilityPanelDockable createUtilityDockable(JComponent component, String title, Dockable neighbour) {
        return createUtilityDockable(component, title, neighbour, DockingConstants.CENTER_REGION, -1);
    }

    public static UtilityPanelDockable createUtilityDockable(JComponent component, String title, Dockable neighbour,
            String region, float split) {

        UtilityPanelDockable result = new UtilityPanelDockable(component, title);
        DockingManager.registerDockable(result);
        DockingManager.dock(result, neighbour, region);
        if (split > 0) {
            DockingManager.setSplitProportion(result, split);
        }
        return result;
    }

    public static void unmaximise(Collection<EditorPanelDockable> editorPanelDockables) {
        for (EditorPanelDockable editorPanelDockable : editorPanelDockables) {
            if (editorPanelDockable.isMaximized()) {
                DockingManager.toggleMaximized(editorPanelDockable);
                editorPanelDockable.setMaximized(false);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static Collection<PanelDockable> getPanelDockables(DockingPort dockingPort) {
        return dockingPort.getDockables();
    }

    public static void processTabEvents(DockingPort dockingPort) {
        for (PanelDockable panelDockable : getPanelDockables(dockingPort)) {
            panelDockable.processTabEvents();
        }
    }

    /**
     * The tabs of a tabbed pane are updated in one pass, as looking up each of them in the pane takes quadratic time
     * with many tabs.
     */
    public static void updateHeaders(DockingPort dockingPort) {
        Set<JTabbedPane> updatedTabbedPanes = new HashSet<>();
        for (PanelDockable panelDockable : getPanelDockables(dockingPort)) {
            Container parent = panelDockable.getComponent().getParent();
            if (parent instanceof JTabbedPane tabbedPane) {
                if (updatedTabbedPanes.add(tabbedPane)) {
                    for (int i = 0; i < tabbedPane.getTabCount(); i++) {
                        if (tabbedPane.getComponentAt(i) instanceof ContentPanel contentPanel) {
                            updateTabHeader(contentPanel.getPanelDockable(), tabbedPane, i);
                        }
                    }
                }
            } else {
                panelDockable.setHeaderVisible(true);
            }
        }
    }

    public static void updateHeader(PanelDockable panelDockable) {
        Container parent = panelDockable.getComponent().getParent();
        if (parent instanceof JTabbedPane tabbedPane) {
            updateTabHeader(panelDockable, tabbedPane, getTabIndex(tabbedPane, panelDockable.getComponent()));
        } else {
            panelDockable.setHeaderVisible(true);
        }
    }

    private static void updateTabHeader(PanelDockable panelDockable, JTabbedPane tabbedPane, int tabIndex) {
        if ((panelDockable == null) || (tabIndex < 0)) {
            return;
        }
        if (panelDockable.isMaximized()) {
            panelDockable.setHeaderVisible(true);
        } else {
            panelDockable.setHeaderVisible(false);
            // A tab that shows the dockable with its current text already is kept, as building it is costly
            if (!(tabbedPane.getTabComponentAt(tabIndex) instanceof DockableTab dockableTab)
                    || !dockableTab.shows(panelDockable)) {

                tabbedPane.setTabComponentAt(tabIndex, new DockableTab(panelDockable));
            }
            tabbedPane.setToolTipTextAt(tabIndex, panelDockable.getToolTip());
        }
    }

    public static void closeTab(JTabbedPane tabbedPane, int tabIndex) {
        if ((tabIndex >= 0) && (tabIndex < tabbedPane.getTabCount())) {
            Component component = tabbedPane.getComponentAt(tabIndex);
            if (component instanceof ContentPanel contentPanel) {
                MainWindow mainWindow = Framework.getInstance().getMainWindow();
                mainWindow.closePanelDockable(contentPanel.getPanelDockable());
            }
        }
    }

    public static int getTabIndex(JTabbedPane tabbedPane, ContentPanel contentPanel) {
        for (int i = 0; i < tabbedPane.getTabCount(); i++) {
            if (tabbedPane.getComponentAt(i) == contentPanel) {
                return i;
            }
        }
        return -1;
    }

    public static void activateNextTab(PanelDockable panelDockable, int step) {
        if (panelDockable != null) {
            Container parent = panelDockable.getComponent().getParent();
            if (parent instanceof JTabbedPane tabbedPane) {
                int index = tabbedPane.getSelectedIndex();
                if (index >= 0) {
                    int nextIndex = Math.floorMod(index + step, tabbedPane.getTabCount());
                    tabbedPane.setSelectedIndex(nextIndex);
                }
            }
        }
    }

}
