package org.workcraft.gui.panels;

import org.workcraft.Framework;
import org.workcraft.dom.visual.SizeHelper;
import org.workcraft.gui.MainWindow;
import org.workcraft.gui.workspace.Path;
import org.workcraft.utils.ColorUtils;
import org.workcraft.utils.GuiUtils;
import org.workcraft.utils.TextUtils;
import org.workcraft.utils.WorkspaceUtils;
import org.workcraft.workspace.Workspace;
import org.workcraft.workspace.WorkspaceEntry;
import org.workcraft.workspace.WorkspaceListener;

import javax.swing.*;
import javax.swing.event.TreeExpansionEvent;
import javax.swing.event.TreeWillExpandListener;
import javax.swing.plaf.basic.BasicTreeUI;
import javax.swing.tree.AbstractLayoutCache;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.ExpandVetoException;
import javax.swing.tree.DefaultTreeCellRenderer;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreeNode;
import javax.swing.tree.TreePath;
import javax.swing.tree.TreeSelectionModel;
import java.awt.*;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * The loaded works, sorted by label, followed by the directories linked by the user, which expand into their
 * files. Works without an editor (e.g. unopened results of a command, or works used by running tasks) are shown
 * in italics.
 */
public class WorkspaceView extends JTree {

    // A directory linked by the user: its path in the workspace (for unlinking) and its directory on disk
    private record LinkedDirectory(Path<String> path, File dir) {
    }

    // Children of a directory are listed from disk when it is first expanded
    private static final class DirectoryNode extends DefaultMutableTreeNode {

        private boolean loaded = false;

        DirectoryNode(Object userObject) {
            super(userObject, true);
        }

        File getDirectory() {
            return (getUserObject() instanceof LinkedDirectory linkedDirectory)
                    ? linkedDirectory.dir() : (File) getUserObject();
        }

    }

    private final DefaultMutableTreeNode rootNode = new DefaultMutableTreeNode();
    private final DefaultTreeModel treeModel = new DefaultTreeModel(rootNode, true);
    private final AtomicBoolean refreshPending = new AtomicBoolean();
    private final AtomicBoolean titlesRefreshPending = new AtomicBoolean();
    // Selection to restore after a rebuild, as rebuilding the tree clears the selection
    private WorkspaceEntry selectedWork = null;
    private boolean rebuilding = false;
    private Map<WorkspaceEntry, String> workLabels = new HashMap<>();

    public WorkspaceView() {
        setModel(treeModel);
        setRootVisible(false);
        setShowsRootHandles(true);
        getSelectionModel().setSelectionMode(TreeSelectionModel.SINGLE_TREE_SELECTION);
        // Rows take the height of their renderer, which pads them and leaves a gap above the linked directories
        setRowHeight(0);
        // The selection is softer while the focus is elsewhere, see WorkspaceTreeUI.paint
        addFocusListener(new FocusAdapter() {
            @Override
            public void focusGained(FocusEvent event) {
                repaint();
            }

            @Override
            public void focusLost(FocusEvent event) {
                repaint();
            }
        });

        setCellRenderer(new WorkspaceCellRenderer());
        ToolTipManager.sharedInstance().registerComponent(this);

        addTreeWillExpandListener(new TreeWillExpandListener() {
            @Override
            public void treeWillExpand(TreeExpansionEvent event) {
                if (event.getPath().getLastPathComponent() instanceof DirectoryNode node) {
                    loadChildren(node);
                }
            }

            @Override
            public void treeWillCollapse(TreeExpansionEvent event) throws ExpandVetoException {
                if (isWorkNode(event.getPath().getLastPathComponent())) {
                    throw new ExpandVetoException(event);
                }
            }
        });

        addTreeSelectionListener(event -> {
            if (!rebuilding) {
                selectedWork = (getSelectedObject() instanceof WorkspaceEntry we) ? we : null;
            }
            // The selection is painted along the whole row, beyond the bounds Swing repaints
            repaint();
        });

        addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                if (SwingUtilities.isLeftMouseButton(event)) {
                    Object object = getObjectAt(event.getPoint());
                    if (event.getClickCount() == 2) {
                        activate(object);
                    } else {
                        show(object);
                    }
                }
            }

            @Override
            public void mousePressed(MouseEvent event) {
                // A press anywhere along a row selects it, not only on its name
                TreePath path = getRowPathAt(event.getPoint());
                if (SwingUtilities.isLeftMouseButton(event) && (path != null) && !path.equals(getSelectionPath())
                        && !isExpandControlAt(path, event.getX())) {

                    setSelectionPath(path);
                }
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
                    activate(getSelectedObject());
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
                refreshTitles();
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

        framework.getTaskManager().addBusyWorksListener(this::refreshTitles);
        refresh();
    }

    /**
     * Schedules a rebuild of the tree. Changes come from any thread, often several at once, so they are coalesced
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

    /**
     * Schedules an update of the titles only (e.g. details set by a tool, a changed mark, an editor opened or
     * closed, tasks started or finished), which keeps the rows and does not list the linked directories again.
     */
    public void refreshTitles() {
        if (!titlesRefreshPending.getAndSet(true)) {
            SwingUtilities.invokeLater(() -> {
                titlesRefreshPending.set(false);
                // A pending rebuild updates the titles too
                if (!refreshPending.get()) {
                    workLabels = getWorkLabels(WorkspaceUtils.getLabelQualifiers());
                    Set<File> workFiles = new HashSet<>();
                    Workspace workspace = Framework.getInstance().getWorkspace();
                    for (WorkspaceEntry we : workLabels.keySet()) {
                        File file = workspace.getFile(we);
                        if (file != null) {
                            workFiles.add(file.getAbsoluteFile());
                        }
                    }
                    updateNodes(rootNode, workFiles);
                }
            });
        }
    }

    // Rows of works, and of their files in linked directories, are measured again, as a longer title would
    // otherwise be cut to the width of the old one; other rows keep their text
    private void updateNodes(DefaultMutableTreeNode parent, Set<File> workFiles) {
        for (int i = 0; i < parent.getChildCount(); i++) {
            DefaultMutableTreeNode node = (DefaultMutableTreeNode) parent.getChildAt(i);
            Object object = node.getUserObject();
            if ((object instanceof WorkspaceEntry)
                    || ((object instanceof File file) && workFiles.contains(file.getAbsoluteFile()))) {

                treeModel.nodeChanged(node);
            }
            updateNodes(node, workFiles);
        }
    }

    // Room for the wider of the marks, so that the names line up whichever mark a work has
    private static int getMarkWidth(FontMetrics metrics) {
        return Math.max(metrics.stringWidth(WorkspaceEntry.CHANGED_MARK),
                metrics.stringWidth(WorkspaceEntry.NOT_WRITABLE_MARK));
    }

    private static Map<WorkspaceEntry, String> getWorkLabels(Map<WorkspaceEntry, String> qualifiers) {
        Map<WorkspaceEntry, String> result = new HashMap<>();
        for (WorkspaceEntry we : Framework.getInstance().getWorkspace().getWorks()) {
            result.put(we, "<html>" + we.getHtmlDetailedLabel(qualifiers.get(we)) + "</html>");
        }
        return result;
    }

    public void setSelectedWork(WorkspaceEntry we) {
        selectedWork = we;
        selectWork(we);
    }

    private void rebuild() {
        Set<Object> expandedObjects = getExpandedObjects();
        Workspace workspace = Framework.getInstance().getWorkspace();
        // Labels look up the files of all works, so they are found once per rebuild rather than per comparison
        // and per paint; every change of a title refreshes the view
        Map<WorkspaceEntry, String> qualifiers = WorkspaceUtils.getLabelQualifiers();
        Map<WorkspaceEntry, String> labels = getWorkLabels(qualifiers);
        List<WorkspaceEntry> wes = new ArrayList<>(labels.keySet());
        WorkspaceUtils.sortByLabel(wes, qualifiers);

        List<LinkedDirectory> linkedDirectories = new ArrayList<>();
        for (Path<String> path : workspace.getPermanentMountPaths()) {
            linkedDirectories.add(new LinkedDirectory(path, workspace.getFile(path)));
        }
        List<File> dirs = linkedDirectories.stream().map(LinkedDirectory::dir).toList();
        linkedDirectories.sort(Comparator.comparing((LinkedDirectory linkedDirectory) -> linkedDirectory.dir().getName(),
                String.CASE_INSENSITIVE_ORDER).thenComparing(linkedDirectory ->
                        String.valueOf(WorkspaceUtils.getLabelQualifier(linkedDirectory.dir(), dirs))));

        rebuilding = true;
        try {
            workLabels = labels;
            rootNode.removeAllChildren();
            addWorkNodes(rootNode, null, wes);
            for (LinkedDirectory linkedDirectory : linkedDirectories) {
                rootNode.add(new DirectoryNode(linkedDirectory));
            }
            treeModel.reload();
            expandWorkNodes(rootNode);
            expandObjects(rootNode, expandedObjects);
            if (wes.contains(selectedWork)) {
                selectWork(selectedWork);
            } else {
                selectedWork = null;
            }
        } finally {
            rebuilding = false;
        }
    }

    private Set<Object> getExpandedObjects() {
        Set<Object> result = new HashSet<>();
        Enumeration<TreePath> expandedPaths = getExpandedDescendants(new TreePath(rootNode));
        while ((expandedPaths != null) && expandedPaths.hasMoreElements()) {
            if (expandedPaths.nextElement().getLastPathComponent() instanceof DirectoryNode node) {
                result.add(node.getUserObject());
            }
        }
        return result;
    }

    // Expands again the directories that were expanded before a rebuild, listing their files anew
    private void expandObjects(DefaultMutableTreeNode parent, Set<Object> expandedObjects) {
        for (int i = 0; i < parent.getChildCount(); i++) {
            if ((parent.getChildAt(i) instanceof DirectoryNode node) && expandedObjects.contains(node.getUserObject())) {
                expandPath(new TreePath(node.getPath()));
                expandObjects(node, expandedObjects);
            }
        }
    }

    private void loadChildren(DirectoryNode node) {
        if (node.loaded) {
            return;
        }
        node.loaded = true;
        File[] files = node.getDirectory().listFiles(file -> !file.isHidden());
        if (files != null) {
            Arrays.sort(files, Comparator.comparing((File file) -> !file.isDirectory())
                    .thenComparing(File::getName, String.CASE_INSENSITIVE_ORDER));

            for (File file : files) {
                node.add(file.isDirectory() ? new DirectoryNode(file) : new DefaultMutableTreeNode(file, false));
            }
        }
        treeModel.nodeStructureChanged(node);
    }

    private List<File> getLinkedDirs() {
        List<File> result = new ArrayList<>();
        for (int i = 0; i < rootNode.getChildCount(); i++) {
            Object object = ((DefaultMutableTreeNode) rootNode.getChildAt(i)).getUserObject();
            if (object instanceof LinkedDirectory linkedDirectory) {
                result.add(linkedDirectory.dir());
            }
        }
        return result;
    }

    // Works shown as part of another one go under its row; also when their parent is not loaded, at the top
    private static void addWorkNodes(DefaultMutableTreeNode parentNode, WorkspaceEntry parent,
            List<WorkspaceEntry> wes) {

        for (WorkspaceEntry we : wes) {
            WorkspaceEntry weParent = wes.contains(we.getParentWork()) ? we.getParentWork() : null;
            if (weParent == parent) {
                boolean hasChildren = wes.stream().anyMatch(child -> child.getParentWork() == we);
                DefaultMutableTreeNode node = new DefaultMutableTreeNode(we, hasChildren);
                parentNode.add(node);
                addWorkNodes(node, we, wes);
            }
        }
    }

    // A work with parts always shows them: its row has no expand control, as works line up at the left edge
    private void expandWorkNodes(DefaultMutableTreeNode parent) {
        for (int i = 0; i < parent.getChildCount(); i++) {
            DefaultMutableTreeNode node = (DefaultMutableTreeNode) parent.getChildAt(i);
            if (isWorkNode(node) && (node.getChildCount() > 0)) {
                expandPath(new TreePath(node.getPath()));
                expandWorkNodes(node);
            }
        }
    }

    private void selectWork(WorkspaceEntry we) {
        Enumeration<TreeNode> nodes = rootNode.depthFirstEnumeration();
        while (nodes.hasMoreElements()) {
            DefaultMutableTreeNode node = (DefaultMutableTreeNode) nodes.nextElement();
            if (node.getUserObject() == we) {
                TreePath path = new TreePath(node.getPath());
                setSelectionPath(path);
                scrollPathToVisible(path);
                return;
            }
        }
    }

    private Object getSelectedObject() {
        TreePath path = getSelectionPath();
        return (path == null) ? null : ((DefaultMutableTreeNode) path.getLastPathComponent()).getUserObject();
    }

    // Path of the row at the point, anywhere along the row, as rows are selected end to end
    private TreePath getRowPathAt(Point point) {
        int row = getClosestRowForLocation(point.x, point.y);
        Rectangle bounds = (row < 0) ? null : getRowBounds(row);
        return ((bounds != null) && (point.y >= bounds.y) && (point.y < bounds.y + bounds.height))
                ? getPathForRow(row) : null;
    }

    private Object getObjectAt(Point point) {
        TreePath path = getRowPathAt(point);
        Object object = (path == null) ? null : ((DefaultMutableTreeNode) path.getLastPathComponent()).getUserObject();
        // A closed work may still be shown until the pending rebuild drops it
        return ((object instanceof WorkspaceEntry we) && (we.getWorkspacePath() == null)) ? null : object;
    }

    // Work of a row: the work itself, or the open work of a file in a linked directory
    private static WorkspaceEntry getWork(Object object) {
        if (object instanceof WorkspaceEntry we) {
            return we;
        }
        // An open work is mounted on its own, so it is found by its file
        return ((object instanceof File file) && file.isFile())
                ? Framework.getInstance().getWorkspace().getWork(file) : null;
    }

    // A click brings the editor of the work forward, keeping the focus here to go on browsing
    private static void show(Object object) {
        WorkspaceEntry we = getWork(object);
        MainWindow mainWindow = Framework.getInstance().getMainWindow();
        if ((we != null) && (mainWindow != null) && mainWindow.hasEditor(we)) {
            mainWindow.showEditor(we);
        }
    }

    // A double-click or Enter moves the focus into the editor of the work, or opens a file that is not loaded; a
    // work without an editor is opened only from its context menu, so that it is not opened by mistake
    private static void activate(Object object) {
        MainWindow mainWindow = Framework.getInstance().getMainWindow();
        if (mainWindow == null) {
            return;
        }
        WorkspaceEntry we = getWork(object);
        if (we != null) {
            if (mainWindow.hasEditor(we)) {
                mainWindow.requestFocus(we);
            }
        } else if ((object instanceof File file) && file.isFile()) {
            mainWindow.openWork(file);
        }
    }

    private void showPopupIfTriggered(MouseEvent event) {
        if (!event.isPopupTrigger()) {
            return;
        }
        TreePath path = getRowPathAt(event.getPoint());
        if (path != null) {
            setSelectionPath(path);
        }
        Object object = getObjectAt(event.getPoint());
        Workspace workspace = Framework.getInstance().getWorkspace();
        JPopupMenu popup = new JPopupMenu();
        if (object instanceof WorkspaceEntry we) {
            WorkspaceMenuItems.addWorkMenuItems(we, popup);
            WorkspaceMenuItems.addCommandMenus(we, popup);
        } else if (object instanceof LinkedDirectory linkedDirectory) {
            JMenuItem miUnlink = new JMenuItem("Unlink");
            miUnlink.addActionListener(e -> workspace.removePermanentMount(linkedDirectory.path()));
            popup.add(miUnlink);
        } else if ((object instanceof File file) && file.isFile()) {
            // An open work is mounted on its own, so it is found by its file
            WorkspaceEntry we = workspace.getWork(file);
            if (we == null) {
                WorkspaceMenuItems.addFileMenuItems(file, popup);
            } else {
                WorkspaceMenuItems.addWorkMenuItems(we, popup);
                WorkspaceMenuItems.addCommandMenus(we, popup);
            }
        }
        // Offered on every row, as a panel full of works leaves no empty area to right-click
        if (popup.getComponentCount() > 0) {
            popup.addSeparator();
        }
        JMenuItem miLink = new JMenuItem("Link directory...");
        miLink.addActionListener(e -> WorkspacePanel.linkDirectories());
        popup.add(miLink);
        popup.show(this, event.getX(), event.getY());
    }

    @Override
    public String getToolTipText(MouseEvent event) {
        Object object = getObjectAt(event.getPoint());
        String text = null;
        if (object instanceof WorkspaceEntry we) {
            File file = Framework.getInstance().getWorkspace().getFile(we);
            text = ((file != null) && file.isFile()) ? TextUtils.escapeHtml(file.getAbsolutePath()) : "Not saved";
            if (Framework.getInstance().getTaskManager().getBusyWorks().contains(we)) {
                text += "<br>Running tasks";
            }
        } else if (object instanceof LinkedDirectory linkedDirectory) {
            text = TextUtils.escapeHtml(linkedDirectory.dir().getAbsolutePath());
        } else if (object instanceof File file) {
            text = TextUtils.escapeHtml(file.getAbsolutePath());
        }
        return (text == null) ? null : "<html>" + text + "</html>";
    }

    @Override
    public void updateUI() {
        setUI(new WorkspaceTreeUI());
        if (getCellRenderer() instanceof JComponent renderer) {
            renderer.updateUI();
        }
    }

    private static final String BULLET = Character.toString(0x2022);

    /**
     * Lays out the works from the left edge, before the column of expand controls; no connecting lines, so the
     * works read as a list.
     */
    private static final class WorkspaceTreeUI extends BasicTreeUI {

        @Override
        protected AbstractLayoutCache.NodeDimensions createNodeDimensions() {
            return new NodeDimensionsHandler() {
                @Override
                public Rectangle getNodeDimensions(Object value, int row, int depth, boolean expanded,
                        Rectangle size) {

                    Rectangle result = super.getNodeDimensions(value, row, depth, expanded, size);
                    if ((result != null) && isWorkNode(value)) {
                        // Parts of a work are indented under it, with their marks below the start of its name
                        int markWidth = getMarkWidth(tree.getFontMetrics(tree.getFont()));
                        result.x = (depth - 1) * markWidth;
                    }
                    return result;
                }
            };
        }

        @Override
        protected void installDefaults() {
            super.installDefaults();
            // Icons of the directories and files close to the expand controls
            setRightChildIndent(SizeHelper.getLayoutHGap() + SizeHelper.getCellHGap() / 2);
        }

        @Override
        public void paint(Graphics g, JComponent c) {
            // Selected rows are highlighted end to end; softer while the focus is elsewhere (e.g. in an editor),
            // where the selection only marks the active work
            Color color = UIManager.getColor("Tree.selectionBackground");
            if ((color != null) && !tree.hasFocus()) {
                color = ColorUtils.mix(color, tree.getBackground());
            }
            int[] rows = tree.getSelectionRows();
            if ((color != null) && (rows != null)) {
                g.setColor(color);
                for (int row : rows) {
                    Rectangle bounds = getRowBounds(row);
                    if (bounds != null) {
                        g.fillRect(0, bounds.y, tree.getWidth(), bounds.height);
                    }
                }
            }
            super.paint(g, c);
        }

        private Rectangle getRowBounds(int row) {
            return getPathBounds(tree, getPathForRow(tree, row));
        }

        @Override
        protected void paintHorizontalPartOfLeg(Graphics g, Rectangle clipBounds, Insets insets, Rectangle bounds,
                TreePath path, int row, boolean isExpanded, boolean hasBeenExpanded, boolean isLeaf) {
        }

        @Override
        protected void paintVerticalPartOfLeg(Graphics g, Rectangle clipBounds, Insets insets, TreePath path) {
        }

    }

    private boolean isExpandControlAt(TreePath path, int x) {
        Rectangle bounds = getPathBounds(path);
        return (bounds != null) && (x < bounds.x) && !isWorkNode(path.getLastPathComponent());
    }

    private static boolean isWorkNode(Object value) {
        return (value instanceof DefaultMutableTreeNode node) && (node.getUserObject() instanceof WorkspaceEntry);
    }

    private final class WorkspaceCellRenderer extends DefaultTreeCellRenderer {

        private String mark = "";
        private Color markColor = null;
        private int markX = 0;
        private boolean bullet = false;

        WorkspaceCellRenderer() {
            // No focus box around the name inside the highlighted row
            setBorderSelectionColor(null);
            // The tree UI highlights the whole row
            setBackgroundSelectionColor(null);
        }

        @Override
        public Component getTreeCellRendererComponent(JTree tree, Object value, boolean isSelected,
                boolean expanded, boolean leaf, int row, boolean hasFocus) {

            super.getTreeCellRendererComponent(tree, value, isSelected, expanded, leaf, row, hasFocus);
            // Text in a soft highlight keeps its usual colour
            if (!isSelected || !tree.hasFocus()) {
                setForeground(getTextNonSelectionColor());
            }
            setFont(tree.getFont());
            mark = "";
            bullet = false;
            // Directories and files keep their icons close to the expand controls
            int left = 0;
            Object object = ((DefaultMutableTreeNode) value).getUserObject();
            if (object instanceof WorkspaceEntry we) {
                setIcon(null);
                if (we.getWorkspacePath() == null) {
                    // A closed work may still be painted until the pending rebuild drops it
                    setText("");
                } else {
                    String label = workLabels.get(we);
                    setText((label != null) ? label : "<html>" + we.getHtmlDetailedLabel() + "</html>");
                    MainWindow mainWindow = Framework.getInstance().getMainWindow();
                    if ((mainWindow != null) && !mainWindow.hasEditor(we)) {
                        setFont(getFont().deriveFont(Font.ITALIC));
                    }
                    if (WorkspaceView.this.getUI() instanceof WorkspaceTreeUI) {
                        // Names line up, leaving room for the mark right before them, as in the editor tab
                        FontMetrics metrics = getFontMetrics(getFont());
                        left = SizeHelper.getCellHGap();
                        // Parts of a work are bulleted, which shows the extent of a long group at a glance
                        bullet = ((DefaultMutableTreeNode) value).getLevel() > 1;
                        if (bullet) {
                            left += metrics.stringWidth(BULLET) + SizeHelper.getCellHGap();
                        }
                        // A temporary work is never marked, so it needs no room for the mark
                        if (!we.isTemporary()) {
                            left += getMarkWidth(metrics);
                        }
                        mark = we.getTitleMark();
                        markColor = we.isNotWritable() ? WorkspaceEntry.NOT_WRITABLE_MARK_COLOR : null;
                        markX = left - metrics.stringWidth(mark);
                    } else {
                        setText(we.getHtmlDetailedTitle());
                    }
                }
            } else if (object instanceof LinkedDirectory linkedDirectory) {
                // Directories of the same name are told apart like works, by a dimmed directory path
                String label = TextUtils.escapeHtml(linkedDirectory.dir().getName());
                String qualifier = WorkspaceUtils.getLabelQualifier(linkedDirectory.dir(), getLinkedDirs());
                if (qualifier != null) {
                    label = GuiUtils.getDimmedHtml(qualifier + "/") + label;
                }
                setText("<html>" + label + "</html>");
            } else if (object instanceof File file) {
                // An open work is mounted on its own, so it is found by its file
                WorkspaceEntry we = file.isFile() ? Framework.getInstance().getWorkspace().getWork(file) : null;
                String fileMark = (we == null) ? "" : we.getHtmlTitleMark();
                setText("<html>" + fileMark + TextUtils.escapeHtml(file.getName()) + "</html>");
            }
            int vGap = SizeHelper.getCellVGap();
            setBorder(BorderFactory.createEmptyBorder(vGap, left, vGap, SizeHelper.getCellHGap()));
            return this;
        }

        @Override
        public void paint(Graphics g) {
            super.paint(g);
            g.setFont(getFont());
            int baseline = getBaseline(getWidth(), getHeight());
            if (bullet) {
                Color foreground = getTextNonSelectionColor();
                g.setColor(ColorUtils.mix(foreground, foreground, WorkspaceView.this.getBackground()));
                g.drawString(BULLET, SizeHelper.getCellHGap(), baseline);
            }
            if (!mark.isEmpty()) {
                g.setColor((markColor != null) ? markColor : getForeground());
                g.drawString(mark, markX, baseline);
            }
        }

    }

}
