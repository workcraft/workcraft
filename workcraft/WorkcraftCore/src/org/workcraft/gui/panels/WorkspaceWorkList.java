package org.workcraft.gui.panels;

import org.workcraft.Framework;
import org.workcraft.gui.MainWindow;
import org.workcraft.utils.ColorUtils;
import org.workcraft.utils.TextUtils;
import org.workcraft.utils.WorkspaceUtils;
import org.workcraft.workspace.WorkspaceEntry;
import org.workcraft.workspace.WorkspaceListener;

import javax.swing.*;
import javax.swing.border.Border;
import java.awt.*;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * List of the loaded works, sorted by label. Works without an editor (e.g. unopened results of a command, or works
 * used by running tasks) are shown dimmed and in italics.
 */
public class WorkspaceWorkList extends JList<WorkspaceEntry> {

    private final DefaultListModel<WorkspaceEntry> listModel = new DefaultListModel<>();
    private final AtomicBoolean refreshPending = new AtomicBoolean();
    // Selection to restore after a rebuild, as clearing the list model clears the selection
    private WorkspaceEntry selectedWork = null;
    private boolean rebuilding = false;

    public WorkspaceWorkList() {
        setModel(listModel);
        setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        setCellRenderer(new WorkCellRenderer());
        ToolTipManager.sharedInstance().registerComponent(this);

        addListSelectionListener(event -> {
            if (!rebuilding && !event.getValueIsAdjusting()) {
                selectedWork = getSelectedValue();
            }
        });

        addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                if (SwingUtilities.isLeftMouseButton(event)) {
                    WorkspaceEntry we = getWorkAt(event.getPoint());
                    if (event.getClickCount() == 2) {
                        openEditor(we);
                    } else {
                        // A click brings an open editor forward; selecting with the keys keeps the focus in the list
                        focusEditor(we);
                    }
                }
            }

            @Override
            public void mousePressed(MouseEvent event) {
                showPopupIfTriggered(event);
            }

            @Override
            public void mouseReleased(MouseEvent event) {
                showPopupIfTriggered(event);
            }
        });

        addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent event) {
                if (event.getKeyCode() == KeyEvent.VK_ENTER) {
                    openEditor(getSelectedValue());
                }
            }
        });

        Framework framework = Framework.getInstance();
        framework.getWorkspace().addListener(new WorkspaceListener() {
            @Override
            public void entryAdded(WorkspaceEntry we) {
                refresh();
            }

            @Override
            public void entryChanged(WorkspaceEntry we) {
                refresh();
            }

            @Override
            public void entryRemoved(WorkspaceEntry we) {
                refresh();
            }

            @Override
            public void workspaceSaved() {
                refresh();
            }

            @Override
            public void workspaceLoaded() {
                refresh();
            }
        });

        framework.getTaskManager().addBusyWorksListener(this::refresh);
        refresh();
    }

    /**
     * Schedules a rebuild of the list. Changes come from any thread, often several at once, so they are coalesced
     * into one rebuild on the event dispatch thread.
     */
    public void refresh() {
        if (!refreshPending.getAndSet(true)) {
            SwingUtilities.invokeLater(() -> {
                refreshPending.set(false);
                rebuild();
            });
        }
    }

    public void setSelectedWork(WorkspaceEntry we) {
        selectedWork = we;
        setSelectedValue(we, true);
    }

    private void rebuild() {
        List<WorkspaceEntry> wes = new ArrayList<>(Framework.getInstance().getWorkspace().getWorks());
        wes.sort(Comparator.comparing(WorkspaceUtils::getLabelName, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(we -> String.valueOf(WorkspaceUtils.getLabelQualifier(we))));

        rebuilding = true;
        try {
            listModel.clear();
            listModel.addAll(wes);
            if (wes.contains(selectedWork)) {
                setSelectedValue(selectedWork, true);
            } else {
                selectedWork = null;
            }
        } finally {
            rebuilding = false;
        }
    }

    private WorkspaceEntry getWorkAt(Point point) {
        int index = locationToIndex(point);
        WorkspaceEntry we = ((index >= 0) && getCellBounds(index, index).contains(point)) ? listModel.get(index) : null;
        return ((we != null) && (we.getWorkspacePath() != null)) ? we : null;
    }

    private static void openEditor(WorkspaceEntry we) {
        MainWindow mainWindow = Framework.getInstance().getMainWindow();
        if ((we != null) && (mainWindow != null)) {
            mainWindow.getOrCreateEditor(we);
            mainWindow.requestFocus(we);
        }
    }

    private static void focusEditor(WorkspaceEntry we) {
        MainWindow mainWindow = Framework.getInstance().getMainWindow();
        if ((we != null) && (mainWindow != null) && mainWindow.hasEditor(we)) {
            mainWindow.requestFocus(we);
        }
    }

    private void showPopupIfTriggered(MouseEvent event) {
        if (event.isPopupTrigger()) {
            WorkspaceEntry we = getWorkAt(event.getPoint());
            if (we != null) {
                setSelectedWork(we);
                JPopupMenu popup = new JPopupMenu();
                WorkspacePopupProvider.addWorkMenuItems(we, popup);
                WorkspacePopupProvider.addCommandMenus(we, popup);
                popup.show(this, event.getX(), event.getY());
            }
        }
    }

    @Override
    public String getToolTipText(MouseEvent event) {
        WorkspaceEntry we = getWorkAt(event.getPoint());
        if (we == null) {
            return null;
        }
        File file = Framework.getInstance().getWorkspace().getFile(we);
        String text = ((file != null) && file.isFile()) ? TextUtils.escapeHtml(file.getAbsolutePath()) : "Not saved";
        if (Framework.getInstance().getTaskManager().getBusyWorks().contains(we)) {
            text += "<br>Running tasks";
        }
        return "<html>" + text + "</html>";
    }

    private static final class WorkCellRenderer extends DefaultListCellRenderer {

        private static final int PADDING_VERTICAL = 2;
        private static final int PADDING_HORIZONTAL = 6;

        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                boolean isSelected, boolean cellHasFocus) {

            super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
            int indent = 0;
            // A closed work may still be painted until the pending rebuild drops it
            if ((value instanceof WorkspaceEntry we) && (we.getWorkspacePath() == null)) {
                setText("");
            } else if (value instanceof WorkspaceEntry we) {
                setText(we.getHtmlDetailedTitle());
                MainWindow mainWindow = Framework.getInstance().getMainWindow();
                if ((mainWindow != null) && !mainWindow.hasEditor(we)) {
                    setFont(getFont().deriveFont(Font.ITALIC));
                    if (!isSelected) {
                        Color foreground = list.getForeground();
                        setForeground(ColorUtils.mix(foreground, foreground, list.getBackground()));
                    }
                }
                // Room for the asterisk of a changed work, so that names line up
                if (!we.isChanged()) {
                    indent = getFontMetrics(getFont()).stringWidth("*");
                }
            }
            Border padding = BorderFactory.createEmptyBorder(PADDING_VERTICAL, PADDING_HORIZONTAL + indent,
                    PADDING_VERTICAL, PADDING_HORIZONTAL);

            setBorder(BorderFactory.createCompoundBorder(getBorder(), padding));
            return this;
        }

    }

}
