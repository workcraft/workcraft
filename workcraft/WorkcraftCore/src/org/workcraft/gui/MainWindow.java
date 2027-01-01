package org.workcraft.gui;

import org.flexdock.docking.Dockable;
import org.flexdock.docking.DockingConstants;
import org.flexdock.docking.DockingManager;
import org.flexdock.docking.DockingPort;
import org.flexdock.docking.defaults.DockingSplitPane;
import org.flexdock.docking.defaults.DefaultDockingStrategy;
import org.flexdock.docking.drag.effects.EffectsManager;
import org.flexdock.docking.drag.preview.GhostPreview;
import org.flexdock.docking.props.PropertyManager;
import org.flexdock.docking.state.DockingState;
import org.flexdock.docking.state.PersistenceException;
import org.flexdock.perspective.Perspective;
import org.flexdock.perspective.PerspectiveManager;
import org.flexdock.perspective.persist.FilePersistenceHandler;
import org.flexdock.perspective.persist.PersistenceHandler;
import org.flexdock.perspective.persist.xml.XMLPersister;
import org.workcraft.Framework;
import org.workcraft.dom.Model;
import org.workcraft.dom.ModelDescriptor;
import org.workcraft.dom.VisualModelDescriptor;
import org.workcraft.dom.math.MathModel;
import org.workcraft.dom.visual.VisualModel;
import org.workcraft.exceptions.DeserialisationException;
import org.workcraft.exceptions.OperationCancelledException;
import org.workcraft.exceptions.SerialisationException;
import org.workcraft.exceptions.VisualModelInstantiationException;
import org.workcraft.gui.dialogs.CreateWorkDialog;
import org.workcraft.gui.editor.GraphEditorPanel;
import org.workcraft.gui.layouts.MultiBorderLayout;
import org.workcraft.gui.panels.*;
import org.workcraft.gui.properties.Settings;
import org.workcraft.gui.properties.SettingsEditorDialog;
import org.workcraft.gui.tabs.*;
import org.workcraft.gui.tasks.TaskFailureNotifier;
import org.workcraft.gui.tools.GraphEditor;
import org.workcraft.gui.tools.GraphEditorTool;
import org.workcraft.gui.workspace.Path;
import org.workcraft.interop.Exporter;
import org.workcraft.interop.Format;
import org.workcraft.interop.FormatFileFilter;
import org.workcraft.interop.Importer;
import org.workcraft.plugins.builtin.settings.EditorCommonSettings;
import org.workcraft.tasks.BasicProgressMonitor;
import org.workcraft.tasks.ExportTask;
import org.workcraft.tasks.ImportOutput;
import org.workcraft.tasks.ImportTask;
import org.workcraft.tasks.Result;
import org.workcraft.tasks.TaskManager;
import org.workcraft.utils.*;
import org.workcraft.workspace.FileFilters;
import org.workcraft.workspace.ModelEntry;
import org.workcraft.workspace.Workspace;
import org.workcraft.workspace.WorkspaceEntry;

import javax.swing.*;
import javax.swing.Timer;
import javax.swing.plaf.MenuBarUI;
import javax.swing.plaf.metal.MetalLookAndFeel;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.font.FontRenderContext;
import java.awt.geom.AffineTransform;
import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.List;
import java.util.stream.Collectors;

public class MainWindow extends JFrame {

    private static final String FLEXDOCK_WORKSPACE = "defaultWorkspace";

    private static final String CONFIG_WINDOW_MAXIMISED = "window.maximised";
    private static final String CONFIG_WINDOW_WIDTH = "window.width";
    private static final String CONFIG_WINDOW_HEIGHT = "window.height";
    private static final String CONFIG_TOOLBAR_GLOBAL_VISIBILITY = "toolbar.global.visibility";
    private static final String CONFIG_TOOLBAR_GLOBAL_POSITION = "toolbar.global.position";
    private static final String CONFIG_TOOLBAR_MODEL_VISIBILITY = "toolbar.model.visibility";
    private static final String CONFIG_TOOLBAR_MODEL_POSITION = "toolbar.model.position";
    private static final String CONFIG_TOOLBAR_CONTROL_VISIBILITY = "toolbar.tool.visibility";
    private static final String CONFIG_TOOLBAR_CONTROL_POSITION = "toolbar.tool.position";

    private static final float DEFAULT_COLUMN_SPLIT = 0.8f;
    private static final String KEY_ABOVE_WORKSPACE = "above|Workspace";

    private static final int DEFAULT_WIDTH = 800;
    private static final int DEFAULT_HEIGHT = 450;

    public static final String TITLE_WORKCRAFT = "Workcraft";
    public static final String TITLE_OUTPUT = "Output";
    public static final String TITLE_PROBLEMS = "Problems";
    public static final String TITLE_JAVASCRIPT = "JavaScript";
    public static final String TITLE_TASKS = "Tasks";
    public static final String TITLE_WORKSPACE = "Workspace";
    public static final String TITLE_PROPERTY_EDITOR = "Property editor";
    public static final String TITLE_MODEL_TOOLS = "Model tools";
    public static final String TITLE_TOOL_CONTROLS = "Tool controls";
    public static final String TITLE_PLACEHOLDER = "";
    private static final String PREFIX_DOCUMENT = "Document";
    private static final String TITLE_CLOSE_WORK = "Close work";
    // Heading and the first items of a list in a dialog; the log gets the whole list
    private static final int MAX_LISTED_LINES = 6;
    private static final String DETAILS_IN_OUTPUT = "\n\nSee Output window for more details.";
    // These questions must hold also if the tasks finish while the dialog is open
    private static final String QUESTION_CLOSE_WITH_TASKS = "\n\nClose and discard their results?";
    private static final String QUESTION_EXIT_WITH_TASKS = "\n\nExit and discard their results?";
    private static final String SYMBOL_INFO = Character.toString((char) 0x2709);
    private static final String SYMBOL_PROBLEM = Character.toString((char) 0x26A0);

    private MultiBorderLayout layout;
    private JPanel content;

    private ScrollDockingPort defaultDockingPort;
    private PanelDockable documentPlaceholder;
    private UtilityPanelDockable outputLogDockable;
    private UtilityPanelDockable errorLogDockable;
    private UtilityPanelDockable javaScriptDockable;
    private UtilityPanelDockable taskManagerDockable;
    private UtilityPanelDockable propertyEditorDockable;
    private UtilityPanelDockable toolControlsDockable;
    private UtilityPanelDockable workspaceDockable;

    private OutputLogPanel outputLogPanel;
    private ErrorLogPanel errorLogPanel;
    private TaskManagerPanel taskManagerPanel;
    private PropertyEditorPanel propertyEditorPanel;
    private ToolControlsPanel toolControlsPanel;
    private WorkspacePanel workspacePanel;
    // Set while showEditor brings an editor forward, so that selecting its tab does not take the keyboard focus
    private boolean keepFocus = false;

    private float columnRatio = 0.87f;
    private final Map<String, Float> columnSplits = new HashMap<>();

    private GraphEditorPanel currentEditor;
    private Menu menu;
    private ToolBar globalToolbar;
    private JToolBar modelToolbar;
    private JToolBar controlToolbar;

    class TaskManagerProgressTimer extends Timer {
        private static final char[] PROGRESS_SYMBOLS = {(char) 0x2596, (char) 0x2598, (char) 0x259D, (char) 0x2597};
        private int progressIndex = 0;

        TaskManagerProgressTimer() {
            super(250, null);
            addActionListener(event -> {
                taskManagerDockable.setTitle(PROGRESS_SYMBOLS[progressIndex] + " " + TITLE_TASKS);
                DockingUtils.updateHeader(taskManagerDockable);
                progressIndex = (progressIndex + 1) % PROGRESS_SYMBOLS.length;
            });
        }

        @Override
        public void start() {
            progressIndex = 0;
            setRepeats(true);
            setInitialDelay(0);
            super.start();
        }

        @Override
        public void stop() {
            super.stop();
            taskManagerDockable.setTitle(TITLE_TASKS);
            DockingUtils.updateHeader(taskManagerDockable);
        }
    }

    private final TaskManagerProgressTimer taskManagerTimer = new TaskManagerProgressTimer();

    private final Map<WorkspaceEntry, EditorPanelDockable> weDockableMap = new HashMap<>();
    private boolean editorsFrozen;

    public MainWindow() {
        super();
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                Framework.getInstance().shutdown();
            }

            @Override
            public void windowActivated(WindowEvent e) {
                // A file is usually made writable or not while Workcraft is in the background
                refreshNotWritableMarks();
            }
        });
    }

    private void createPanels() {
        workspacePanel = new WorkspacePanel();
        workspacePanel.setVisible(true);

        outputLogPanel = new OutputLogPanel(this::updateOutputTitle);
        outputLogPanel.captureStream();

        errorLogPanel = new ErrorLogPanel(this::updateErrorTitle);
        errorLogPanel.captureStream();

        taskManagerPanel = new TaskManagerPanel(this::updateTaskManagerTitle);

        propertyEditorPanel = new PropertyEditorPanel();
        toolControlsPanel = new ToolControlsPanel();
        setMinimumSize(new Dimension(DEFAULT_WIDTH, DEFAULT_HEIGHT));
    }

    private void updateOutputTitle() {
        if (outputLogDockable.isHiddenTab() && !outputLogPanel.isEmpty()) {
            outputLogDockable.setTitle(SYMBOL_INFO + " " + TITLE_OUTPUT);
        } else {
            outputLogDockable.setTitle(TITLE_OUTPUT);
        }
        DockingUtils.updateHeader(outputLogDockable);
    }

    private void updateErrorTitle() {
        if (errorLogDockable.isHiddenTab() && !errorLogPanel.isEmpty()) {
            errorLogDockable.setTitle(SYMBOL_PROBLEM + " " + TITLE_PROBLEMS);
        } else {
            errorLogDockable.setTitle(TITLE_PROBLEMS);
        }
        DockingUtils.updateHeader(errorLogDockable);
    }

    private void updateTaskManagerTitle() {
        if (taskManagerDockable.isHiddenTab() && !taskManagerPanel.isEmpty()) {
            if (!taskManagerTimer.isRunning()) {
                taskManagerTimer.start();
            }
        } else if (taskManagerTimer.isRunning()) {
            taskManagerTimer.stop();
        }
    }

    public GraphEditor getOrCreateEditor(WorkspaceEntry we) {
        return GuiUtils.callOnEdt(() -> getOrCreateEditorOnEdt(we));
    }

    private GraphEditor getOrCreateEditorOnEdt(WorkspaceEntry we) {
        EditorPanelDockable editorPanelDockable = weDockableMap.get(we);
        if (editorPanelDockable == null) {
            return createEditor(we);
        }
        // Check if the currently active editor is the needed one (it is often the case)
        GraphEditor currentEditor = getCurrentEditor();
        if ((currentEditor != null) && (currentEditor.getWorkspaceEntry() == we)) {
            return currentEditor;
        }
        requestFocus(editorPanelDockable);
        return getEditor(editorPanelDockable);
    }

    public boolean isEditorsFrozen() {
        return editorsFrozen;
    }

    /**
     * Frozen editors show a snapshot instead of their models, including editors opened meanwhile, which are blank.
     */
    public void setEditorsFrozen(boolean frozen) {
        List<GraphEditorPanel> editorPanels = weDockableMap.values().stream()
                .map(this::getEditor)
                .filter(GraphEditorPanel.class::isInstance)
                .map(GraphEditorPanel.class::cast)
                .toList();

        // Snapshots are painted from the models, hence taken before freezing
        editorPanels.forEach(frozen ? GraphEditorPanel::takeSnapshot : GraphEditorPanel::dropSnapshot);
        editorsFrozen = frozen;
        editorPanels.forEach(GraphEditorPanel::repaint);
    }

    private GraphEditor createEditor(WorkspaceEntry we) {
        EditorPanelDockable editorPanelDockable;
        GraphEditorPanel editorPanel = new GraphEditorPanel(we);
        String title = we.getHtmlDetailedTitle();
        String persistentID = PREFIX_DOCUMENT + we.getWorkspacePath();
        if (weDockableMap.isEmpty()) {
            editorPanelDockable = DockingUtils.createEditorDockable(editorPanel, title, documentPlaceholder, persistentID);
            DockingManager.close(documentPlaceholder);
            DockingManager.unregisterDockable(documentPlaceholder);
            // Its discarded tabbed pane still holds the editor, which would keep the work in memory after closing
            documentPlaceholder.clearTabListeners();
        } else {
            Collection<EditorPanelDockable> editorPanelDockables = weDockableMap.values();
            DockingUtils.unmaximise(editorPanelDockables);
            EditorPanelDockable firstEditorPanelDockable = editorPanelDockables.iterator().next();
            editorPanelDockable = DockingUtils.createEditorDockable(editorPanel, title, firstEditorPanelDockable, persistentID);
        }
        weDockableMap.put(we, editorPanelDockable);
        refreshEditorTitles();
        requestFocus(editorPanel);
        setWorkActionsEnabledness(true);
        // Refresh bounding boxes of all model components, so connections are clipped correctly
        VisualModel visualModel = we.getModelEntry().getVisualModel();
        if (visualModel != null) {
            ModelUtils.refreshBoundingBox(visualModel);
        }
        editorPanel.zoomFit();
        return editorPanel;
    }

    private void registerUtilityPanelDockable(UtilityPanelDockable utilityPanelDockable) {
        if (!defaultDockingPort.getDockables().contains(utilityPanelDockable)) {
            utilityPanelDockable.setClosed(true);
            DockingManager.close(utilityPanelDockable);
        }
        menu.registerUtilityPanelDockable(utilityPanelDockable);
    }

    public void startup() {
        MainWindowIconManager.apply(this);
        setTitle(TITLE_WORKCRAFT);

        // Create main menu
        menu = new Menu();
        MenuBarUI menuUI = menu.getUI();
        setJMenuBar(menu);
        menu.updateRecentMenu();

        // Tweak look-and-feel
        updateLookAndFeel();
        if (DesktopApi.getOs().isMac()) {
            // Menu UI needs to be restored for OSX (global menu Look-and-Feel)
            menu.setUI(menuUI);
        }

        // Create content panel and docking ports
        layout = new MultiBorderLayout();
        content = new JPanel(layout);
        setContentPane(content);
        defaultDockingPort = new ScrollDockingPort();
        content.add(defaultDockingPort, BorderLayout.CENTER);

        // Create toolbars
        globalToolbar = new ToolBar();
        modelToolbar = new JToolBar(TITLE_MODEL_TOOLS);
        controlToolbar = new JToolBar(TITLE_TOOL_CONTROLS);
        menu.registerToolbar(globalToolbar);
        menu.registerToolbar(modelToolbar);
        menu.registerToolbar(controlToolbar);
        loadToolbarParametersFromConfig();
        loadWindowGeometryFromConfig();

        // Create dockable panels
        createPanels();
        createDockingLayout();

        // Display window in its default state
        setVisible(true);
        DockingUtils.updateHeaders(defaultDockingPort);
        setWorkActionsEnabledness(false);
        updateUtilityPanelDockableVisibility();
        SwingUtilities.invokeLater(this::restoreDockingLayout);

        new Thread(() -> {
            // Hack to fix the annoying delay occurring when createGlyphVector is called for the first time
            Font font = new Font(Font.SANS_SERIF, Font.PLAIN, 1);
            FontRenderContext frc = new FontRenderContext(new AffineTransform(), true, true);
            font.createGlyphVector(frc, TITLE_PLACEHOLDER);
            // Force SVG rendering classes to load
            GuiUtils.createIconFromSVG("images/icon.svg");
        }).start();
    }

    private void updateLookAndFeel() {
        boolean isDefaultLafStyle = EditorCommonSettings.getDialogStyle().isDefaultLafStyle();
        JDialog.setDefaultLookAndFeelDecorated(isDefaultLafStyle);
        MetalLookAndFeel.setCurrentTheme(new SilverOceanTheme());
        LookAndFeelHelper.setDefaultLookAndFeel();
        SwingUtilities.updateComponentTreeUI(this);
    }

    private void setWorkActionsEnabledness(boolean enable) {
        menu.setExportMenuState(enable);
        MainWindowActions.MERGE_WORK_ACTION.setEnabled(enable);
        MainWindowActions.CLOSE_ACTIVE_EDITOR_ACTION.setEnabled(enable);
        MainWindowActions.CLOSE_ALL_EDITORS_ACTION.setEnabled(enable);
        MainWindowActions.SAVE_WORK_ACTION.setEnabled(enable);
        MainWindowActions.SAVE_WORK_AS_ACTION.setEnabled(enable);
        MainWindowActions.EDIT_DELETE_ACTION.setEnabled(enable);
        MainWindowActions.EDIT_SELECT_ALL_ACTION.setEnabled(enable);
        MainWindowActions.EDIT_SELECT_INVERSE_ACTION.setEnabled(enable);
        MainWindowActions.EDIT_SELECT_NONE_ACTION.setEnabled(enable);
        if (!enable) {
            MainWindowActions.EDIT_UNDO_ACTION.setEnabled(false);
            MainWindowActions.EDIT_REDO_ACTION.setEnabled(false);
            MainWindowActions.EDIT_CUT_ACTION.setEnabled(false);
            MainWindowActions.EDIT_COPY_ACTION.setEnabled(false);
            MainWindowActions.EDIT_PASTE_ACTION.setEnabled(false);
        }
        MainWindowActions.VIEW_ZOOM_IN.setEnabled(enable);
        MainWindowActions.VIEW_ZOOM_OUT.setEnabled(enable);
        MainWindowActions.VIEW_ZOOM_DEFAULT.setEnabled(enable);
        MainWindowActions.VIEW_PAN_CENTER.setEnabled(enable);
        MainWindowActions.VIEW_ZOOM_FIT.setEnabled(enable);
        MainWindowActions.VIEW_PAN_LEFT.setEnabled(enable);
        MainWindowActions.VIEW_PAN_UP.setEnabled(enable);
        MainWindowActions.VIEW_PAN_RIGHT.setEnabled(enable);
        MainWindowActions.VIEW_PAN_DOWN.setEnabled(enable);
    }

    public void updateMainMenuState(boolean canModify) {
        menu.updateCommandsMenuState(canModify);
    }

    public void togglePanelDockableMaximized(PanelDockable panelDockable) {
        if (panelDockable != null) {
            DockingManager.toggleMaximized(panelDockable);
            panelDockable.setMaximized(!panelDockable.isMaximized());
            // The panels are not updated while maximised, and the editor's tools may have changed meanwhile
            if (!panelDockable.isMaximized()) {
                updateUtilityPanelDockableVisibility();
            }
        }
    }

    public void closePanelDockable(PanelDockable panelDockable) {
        if (panelDockable instanceof EditorPanelDockable editorPanelDockable) {
            closeEditorPanelDockable(editorPanelDockable, true);
        } else if (panelDockable instanceof UtilityPanelDockable utilityPanelDockable) {
            closeUtilityPanelDockable(utilityPanelDockable);
        }
    }

    private void closeEditorPanelDockable(EditorPanelDockable editorPanelDockable, boolean promptSave) {
        closeEditorPanelDockable(editorPanelDockable, promptSave, true);
    }

    private void closeEditorPanelDockable(EditorPanelDockable editorPanelDockable, boolean promptSave,
            boolean refreshTitles) {

        GraphEditor editor = getEditor(editorPanelDockable);
        if (editor == null) {
            return;
        }
        WorkspaceEntry we = editor.getWorkspaceEntry();
        TaskManager taskManager = Framework.getInstance().getTaskManager();
        taskManager.holdResults(Collections.singleton(we));
        try {
            // Switch to default tool in case there were captured mementos
            Toolbox toolbox = getToolbox(we);
            toolbox.selectDefaultTool();
            // Ask about running tasks and unsaved changes if necessary
            if (promptSave) {
                confirmCancellingTasksOrCancel(Collections.singleton(we), QUESTION_CLOSE_WITH_TASKS);
                saveChangedWorkOrCancel(we);
            }
            // Un-maximise the editor panel
            if (DockingManager.isMaximized(editorPanelDockable)) {
                togglePanelDockableMaximized(editorPanelDockable);
            }
            EditorPanelDockable removedEditorPanelDockable = weDockableMap.remove(we);
            if (removedEditorPanelDockable != null) {
                removedEditorPanelDockable.clearTabListeners();
            }
            if (editor instanceof GraphEditorPanel editorPanel) {
                editorPanel.dispose();
            }
            // A work is loaded only while it has an editor; a No to saving discards
            Framework.getInstance().closeWork(we);
            // Closing a work may change the labels of the others, e.g. of the same file name
            if (refreshTitles) {
                refreshEditorTitles();
            }
            // Remove commands menu and update property editor panel
            if (currentEditor == editor) {
                menu.setCommandsMenus(null);
                currentEditor = null;
                propertyEditorPanel.clear();
                setPropertyEditorTitle(TITLE_PROPERTY_EDITOR);
            }
            // If no more editor panel dockables left, then activate the document placeholder
            if (weDockableMap.isEmpty()) {
                DockingManager.registerDockable(documentPlaceholder);
                DockingManager.dock(documentPlaceholder, editorPanelDockable, DockingConstants.CENTER_REGION);
                setWorkActionsEnabledness(false);
                updateToolbars(null, null);
                propertyEditorPanel.clear();
                toolControlsPanel.setContent(null);
                displayUtilityPanelDockable(propertyEditorDockable);
                closeUtilityPanelDockable(toolControlsDockable);
                setPropertyEditorTitle(TITLE_PROPERTY_EDITOR);
            }
            // Unregister editor panel dockable from docking manager
            DockingManager.close(editorPanelDockable);
            DockingManager.unregisterDockable(editorPanelDockable);
            editorPanelDockable.setClosed(true);
        } catch (OperationCancelledException ignored) {
            // Operation cancelled by the user
        } finally {
            taskManager.releaseResults(Collections.singleton(we));
        }
    }

    private void saveChangedWorkOrCancel(WorkspaceEntry we) throws OperationCancelledException {
        if (we.isChanged()) {
            requestFocus(we);
            File file = Framework.getInstance().getWorkspace().getFile(we);
            boolean nonWritable = FileUtils.isNonWritableFile(file);
            if (nonWritable) {
                // The path would make the dialog too wide, so it goes to the log only
                LogUtils.logWarning("File '" + file.getPath() + "' is not writable");
            }
            String message = nonWritable
                    ? "Work '" + we.getTitle() + "' has unsaved changes, but its file cannot be written.\n"
                            + "Save to a different file before closing?"
                    : "Work '" + we.getTitle() + "' has unsaved changes.\n" + "Save before closing?";

            switch (DialogUtils.showYesNoCancel(message, TITLE_CLOSE_WORK)) {
                case JOptionPane.YES_OPTION -> {
                    boolean hasFile = (file != null) && file.exists() && !nonWritable;
                    File target = hasFile ? file : chooseSaveFileOrCancel(we);
                    String error = saveWorkOrGetError(we, target);
                    if (error != null) {
                        reportSaveErrorsOrCancel(Collections.singleton("'" + we.getTitle() + "': " + error), true);
                    }
                }
                case JOptionPane.NO_OPTION -> { }
                default -> throw new OperationCancelledException();
            }
        }
    }

    private void setToolbarVisibility(JToolBar toolbar, boolean visibility) {
        menu.setToolbarVisibility(toolbar, visibility);
        toolbar.setVisible(visibility);
    }

    private void closeUtilityPanelDockable(UtilityPanelDockable utilityPanelDockable) {
        menu.setUtilityPanelDockableVisibility(utilityPanelDockable, false);
        if (isColumnPanel(utilityPanelDockable)) {
            rememberColumnRatio();
            rememberColumnSplit(utilityPanelDockable);
        }
        DockingManager.close(utilityPanelDockable);
        utilityPanelDockable.setClosed(true);
    }

    public void displayUtilityPanelDockable(UtilityPanelDockable utilityPanelDockable) {
        if (isColumnPanel(utilityPanelDockable) && !isColumnDocked()) {
            // Flexdock cannot restore the first panel of the empty column (the recorded relative parents are closed)
            boolean displayed = DockingManager.dock(utilityPanelDockable, defaultDockingPort, DockingConstants.EAST_REGION);
            if (displayed) {
                DockingManager.setSplitProportion(utilityPanelDockable, columnRatio);
            }
            utilityPanelDockable.setClosed(!displayed);
            menu.setUtilityPanelDockableVisibility(utilityPanelDockable, displayed);
        } else if ((utilityPanelDockable == workspaceDockable) && (getColumnPort() != null)) {
            // Dock below the whole column (not relative to a single panel, which would give up part of its space)
            boolean displayed = DockingManager.dock(utilityPanelDockable, getColumnPort(), DockingConstants.SOUTH_REGION);
            if (displayed) {
                DockingManager.setSplitProportion(utilityPanelDockable, columnSplits.getOrDefault(KEY_ABOVE_WORKSPACE, DEFAULT_COLUMN_SPLIT));
            }
            utilityPanelDockable.setClosed(!displayed);
            menu.setUtilityPanelDockableVisibility(utilityPanelDockable, displayed);
        } else {
            updateColumnRelativeParent(utilityPanelDockable);
            boolean displayed = DockingManager.display(utilityPanelDockable);
            utilityPanelDockable.setClosed(!displayed);
            menu.setUtilityPanelDockableVisibility(utilityPanelDockable, displayed);
        }
    }

    private boolean isColumnPanel(UtilityPanelDockable utilityPanelDockable) {
        return (utilityPanelDockable == propertyEditorDockable) || (utilityPanelDockable == toolControlsDockable)
                || (utilityPanelDockable == workspaceDockable);
    }

    private boolean isColumnDocked() {
        return isDocked(propertyEditorDockable) || isDocked(toolControlsDockable) || isDocked(workspaceDockable);
    }

    private DockingPort getColumnPort() {
        // Docking port containing the open Property editor or Tool controls panels
        if (defaultDockingPort.getDockedComponent() instanceof DockingSplitPane splitPane) {
            for (Component component : new Component[] {splitPane.getLeftComponent(), splitPane.getRightComponent()}) {
                if ((component instanceof DockingPort dockingPort)
                        && (SwingUtilities.isDescendingFrom(propertyEditorDockable.getComponent(), component)
                        || SwingUtilities.isDescendingFrom(toolControlsDockable.getComponent(), component))) {

                    return dockingPort;
                }
            }
        }
        return null;
    }

    private void rememberColumnRatio() {
        if ((defaultDockingPort.getDockedComponent() instanceof DockingSplitPane splitPane)
                && (splitPane.getOrientation() == JSplitPane.HORIZONTAL_SPLIT)
                && (splitPane.getPercent() > 0.0) && (splitPane.getPercent() < 1.0)) {

            columnRatio = (float) splitPane.getPercent();
        }
    }

    private void rememberColumnSplit(UtilityPanelDockable utilityPanelDockable) {
        // Remember the divider position between the panel and its neighbour in the column, as Flexdock loses it
        Component component = utilityPanelDockable.getComponent();
        if ((SwingUtilities.getAncestorOfClass(DockingSplitPane.class, component) instanceof DockingSplitPane splitPane)
                && (splitPane.getOrientation() == JSplitPane.VERTICAL_SPLIT)
                && (splitPane.getPercent() > 0.0) && (splitPane.getPercent() < 1.0)) {

            Dockable top = getSingleDockable(splitPane.getTopComponent());
            Dockable bottom = getSingleDockable(splitPane.getBottomComponent());
            if (bottom == workspaceDockable) {
                columnSplits.put(KEY_ABOVE_WORKSPACE, (float) splitPane.getPercent());
            }
            if ((top != null) && (bottom != null)) {
                columnSplits.put(top.getPersistentId() + "|" + bottom.getPersistentId(), (float) splitPane.getPercent());
            }
        }
    }

    private Dockable getSingleDockable(Component component) {
        if (component instanceof DockingPort dockingPort) {
            Set<?> dockables = dockingPort.getDockables();
            if ((dockables.size() == 1) && (dockables.iterator().next() instanceof Dockable dockable)) {
                return dockable;
            }
        }
        return null;
    }

    private void updateColumnRelativeParent(UtilityPanelDockable utilityPanelDockable) {
        // Property editor, Tool controls and Workspace form a column (in this order, top to bottom) on the right.
        // Flexdock records the relative parent at the time of closing, which may be a panel that is closed
        // now or the one that would give up its space, so dock next to the nearest open neighbour in the column.
        UtilityPanelDockable relativeParent = null;
        String region = DockingConstants.NORTH_REGION;
        if (utilityPanelDockable == propertyEditorDockable) {
            relativeParent = isDocked(toolControlsDockable) ? toolControlsDockable : workspaceDockable;
        } else if (utilityPanelDockable == toolControlsDockable) {
            relativeParent = isDocked(propertyEditorDockable) ? propertyEditorDockable : workspaceDockable;
            region = isDocked(propertyEditorDockable) ? DockingConstants.SOUTH_REGION : DockingConstants.NORTH_REGION;
        }
        DockingState dockingState = PerspectiveManager.getInstance().getDockingState(utilityPanelDockable);
        if ((relativeParent != null) && isDocked(relativeParent) && (dockingState != null)
                && ((dockingState.getRelativeParent() != relativeParent) || !region.equals(dockingState.getRegion()))) {

            dockingState.setRelativeParent(relativeParent);
            dockingState.setRegion(region);
            boolean isTop = DockingConstants.NORTH_REGION.equals(region);
            String key = isTop
                    ? utilityPanelDockable.getPersistentId() + "|" + relativeParent.getPersistentId()
                    : relativeParent.getPersistentId() + "|" + utilityPanelDockable.getPersistentId();

            dockingState.setSplitRatio(columnSplits.getOrDefault(key, DEFAULT_COLUMN_SPLIT));
        }
    }

    public void toggleUtilityPanelDockable(UtilityPanelDockable utilityPanelDockable) {
        if (utilityPanelDockable.isClosed()) {
            displayUtilityPanelDockable(utilityPanelDockable);
        } else {
            closePanelDockable(utilityPanelDockable);
        }
    }

    private GraphEditor getEditor(EditorPanelDockable editorPanelDockable) {
        JComponent content = (editorPanelDockable == null) ? null : editorPanelDockable.getComponent().getContent();
        return (content instanceof GraphEditor) ? (GraphEditor) content : null;
    }

    public EditorPanelDockable getEditorPanelDockable(GraphEditor editor) {
        for (EditorPanelDockable editorPanelDockable : weDockableMap.values()) {
            if (editor == getEditor(editorPanelDockable)) {
                return editorPanelDockable;
            }
        }
        return null;
    }

    private void createDockingLayout() {
        // Setup docking manger (should go before perspective manager for correctly restoring window layout)
        EffectsManager.setPreview(new GhostPreview());
        DockingManager.setFloatingEnabled(true);
        // No auto-persist: its shutdown hook would save the layout of an abnormal exit (e.g. with editors open,
        // which leaves out the document placeholder and hides all editors on the next start); shutdown saves it
        // Select the first tab of a group (e.g. Output) unless the layout stores another one
        DockingManager.setSelectFirstTabByDefault(true);
        PropertyManager.getDockingPortRoot().setTabPlacement(SwingConstants.TOP);

        // Keep split dividers at their intended percentage on resize (prevents size drifting on layout restore)
        DefaultDockingStrategy.keepConstantPercentage(true);

        // Set default perspective
        PerspectiveManager pm = PerspectiveManager.getInstance();
        pm.add(new Perspective(FLEXDOCK_WORKSPACE, FLEXDOCK_WORKSPACE));
        pm.setCurrentPerspective(FLEXDOCK_WORKSPACE, true);
        PerspectiveManager.setRestoreFloatingOnLoad(true);

        float xSplit = 0.87f;
        float ySplit = 0.8f;

        documentPlaceholder = DockingUtils.createPlaceholderDockable(new DocumentPlaceholderPanel(),
                TITLE_PLACEHOLDER, defaultDockingPort);

        workspaceDockable = DockingUtils.createUtilityDockable(workspacePanel,
                TITLE_WORKSPACE, documentPlaceholder, DockingManager.EAST_REGION, xSplit);

        propertyEditorDockable = DockingUtils.createUtilityDockable(propertyEditorPanel,
                TITLE_PROPERTY_EDITOR, workspaceDockable, DockingManager.NORTH_REGION, ySplit);

        toolControlsDockable = DockingUtils.createUtilityDockable(toolControlsPanel,
                TITLE_TOOL_CONTROLS, propertyEditorDockable, DockingManager.SOUTH_REGION, 0.3f);

        outputLogDockable = DockingUtils.createUtilityDockable(outputLogPanel, TITLE_OUTPUT, documentPlaceholder,
                DockingManager.SOUTH_REGION, ySplit);

        outputLogDockable.registerUpdater(this::updateOutputTitle);

        errorLogDockable = DockingUtils.createUtilityDockable(errorLogPanel, TITLE_PROBLEMS, outputLogDockable);
        errorLogDockable.registerUpdater(this::updateErrorTitle);

        javaScriptDockable = DockingUtils.createUtilityDockable(new JavaScriptPanel(),
                TITLE_JAVASCRIPT, outputLogDockable);

        taskManagerDockable = DockingUtils.createUtilityDockable(taskManagerPanel, TITLE_TASKS, outputLogDockable);
        taskManagerDockable.registerUpdater(this::updateTaskManagerTitle);

        registerUtilityPanelDockable(outputLogDockable);
        registerUtilityPanelDockable(errorLogDockable);
        registerUtilityPanelDockable(javaScriptDockable);
        registerUtilityPanelDockable(taskManagerDockable);
        registerUtilityPanelDockable(propertyEditorDockable);
        registerUtilityPanelDockable(toolControlsDockable);
        registerUtilityPanelDockable(workspaceDockable);

        // Make Output the active tab in the default layout (docking each subsequent tab normally
        // activates that tab, so without this measure the last docked Tasks tab would end up active).
        if (outputLogDockable.getComponent().getParent() instanceof JTabbedPane tabbedPane) {
            tabbedPane.setSelectedComponent(outputLogDockable.getComponent());
        }
    }

    private void restoreDockingLayout() {
        // Load and apply the saved layout once the default layout is built (loading earlier would let it
        // overwrite the loaded docking state). Called via invokeLater to let Flexdock deferred listeners
        // settle, otherwise restoreLayout() rebuilds the dock tree while they record corrupted split ratios.
        File file = new File(Framework.UILAYOUT_FILE_PATH);
        PersistenceHandler persistenceHandler = new FilePersistenceHandler(file, XMLPersister.newDefaultInstance());
        PerspectiveManager.setPersistenceHandler(persistenceHandler);
        boolean layoutLoaded;
        try {
            layoutLoaded = DockingManager.loadLayoutModel();
        } catch (IOException | PersistenceException e) {
            LogUtils.logWarning("Window layout could not be loaded from '" + file.getAbsolutePath() + "'.");
            layoutLoaded = false;
        }

        if (layoutLoaded) {
            DockingManager.restoreLayout();
            // The restored dock tree has new tab/split containers, so headers need to be updated
            DockingUtils.updateHeaders(defaultDockingPort);
        }

        syncUtilityPanelDockableVisibility(outputLogDockable);
        syncUtilityPanelDockableVisibility(errorLogDockable);
        syncUtilityPanelDockableVisibility(javaScriptDockable);
        syncUtilityPanelDockableVisibility(taskManagerDockable);
        syncUtilityPanelDockableVisibility(propertyEditorDockable);
        syncUtilityPanelDockableVisibility(toolControlsDockable);
        syncUtilityPanelDockableVisibility(workspaceDockable);
    }

    // The returned busy works are not cancelled yet; detached works are not asked about, as the user cannot see them
    private Collection<WorkspaceEntry> confirmCancellingTasksOrCancel(Collection<WorkspaceEntry> candidates,
            String question) throws OperationCancelledException {

        Collection<WorkspaceEntry> wes = Framework.getInstance().getTaskManager().getBusyWorks().stream()
                .filter(we -> (we.getWorkspacePath() != null) && candidates.contains(we))
                .toList();

        if (!wes.isEmpty()) {
            String titles = wes.stream().map(we -> "'" + we.getTitle() + "'").collect(Collectors.joining(", "));
            String message = "Tasks are still running on " + titles + ".";
            if (!DialogUtils.showConfirmWarning(message, question, TITLE_WORKCRAFT, false)) {
                throw new OperationCancelledException();
            }
        }
        return wes;
    }

    private void syncUtilityPanelDockableVisibility(UtilityPanelDockable utilityPanelDockable) {
        boolean docked = isDocked(utilityPanelDockable);
        utilityPanelDockable.setClosed(!docked);
        menu.setUtilityPanelDockableVisibility(utilityPanelDockable, docked);
    }

    public void shutdown() throws OperationCancelledException {
        TaskManager taskManager = Framework.getInstance().getTaskManager();
        Collection<WorkspaceEntry> busyWes = taskManager.getBusyWorks();
        taskManager.holdResults(busyWes);
        try {
            closeWorksOrCancel(busyWes);
        } finally {
            taskManager.releaseResults(busyWes);
        }
        saveWindowGeometryToConfig();
        saveToolbarParametersToConfig();
        // Capture the window layout while the dock tree is still fully attached and visible.
        saveDockingLayout();

        content.remove(defaultDockingPort);
        outputLogPanel.releaseStream();
        errorLogPanel.releaseStream();
        setVisible(false);
    }

    private void closeWorksOrCancel(Collection<WorkspaceEntry> candidates) throws OperationCancelledException {
        // Ask before the save prompts, but cancel the tasks only once nothing can abort the exit
        Collection<WorkspaceEntry> busyWes = confirmCancellingTasksOrCancel(candidates, QUESTION_EXIT_WITH_TASKS);
        Workspace workspace = Framework.getInstance().getWorkspace();
        // Works without an open editor would be lost too, so offer to save all of them
        saveChangedWorksOrCancel(workspace.getWorks(), true);
        closeEditorPanelDockables();
        if (!weDockableMap.isEmpty()) {
            throw new OperationCancelledException();
        }
        busyWes.forEach(Framework.getInstance().getTaskManager()::cancelTasks);
    }

    private static void saveDockingLayout() {
        try {
            DockingManager.storeLayoutModel();
        } catch (IOException | PersistenceException e) {
            LogUtils.logWarning("Window layout could not be saved to '" + Framework.UILAYOUT_FILE_PATH + "'.");
        }
    }

    private void loadToolbarParametersFromConfig() {
        loadToolbarParametersFromConfig(globalToolbar,
                CONFIG_TOOLBAR_GLOBAL_VISIBILITY,
                CONFIG_TOOLBAR_GLOBAL_POSITION);

        loadToolbarParametersFromConfig(modelToolbar,
                CONFIG_TOOLBAR_MODEL_VISIBILITY,
                CONFIG_TOOLBAR_MODEL_POSITION);

        loadToolbarParametersFromConfig(controlToolbar,
                CONFIG_TOOLBAR_CONTROL_VISIBILITY,
                CONFIG_TOOLBAR_CONTROL_POSITION);
    }

    private void loadToolbarParametersFromConfig(JToolBar toolbar, String keyVisibility, String keyPosition) {
        final Framework framework = Framework.getInstance();

        boolean visible = true;
        String visibleVal = framework.getConfigVar(keyVisibility, false);
        if (visibleVal != null) {
            visible = Boolean.parseBoolean(visibleVal);
        }
        setToolbarVisibility(toolbar, visible);

        String position = framework.getConfigVar(keyPosition, false);
        if (position == null) {
            position = BorderLayout.NORTH;
        }
        if (BorderLayout.EAST.equals(position) || BorderLayout.WEST.equals(position)) {
            toolbar.setOrientation(ToolBar.VERTICAL);
        } else {
            toolbar.setOrientation(ToolBar.HORIZONTAL);
        }
        add(toolbar, position);
    }

    private void saveToolbarParametersToConfig() {
        saveToolbarParametersToConfig(globalToolbar,
                CONFIG_TOOLBAR_GLOBAL_VISIBILITY,
                CONFIG_TOOLBAR_GLOBAL_POSITION);

        saveToolbarParametersToConfig(modelToolbar,
                CONFIG_TOOLBAR_MODEL_VISIBILITY,
                CONFIG_TOOLBAR_MODEL_POSITION);

        saveToolbarParametersToConfig(controlToolbar,
                CONFIG_TOOLBAR_CONTROL_VISIBILITY,
                CONFIG_TOOLBAR_CONTROL_POSITION);
    }

    private void saveToolbarParametersToConfig(JToolBar toolbar, String keyVisibility, String keyPosition) {
        final Framework framework = Framework.getInstance();

        String visibleVal = String.valueOf(toolbar.isVisible());
        framework.setConfigVar(keyVisibility, visibleVal, false);

        Object positionVal = layout.getConstraints(toolbar);
        if (positionVal instanceof String) {
            framework.setConfigVar(keyPosition, (String) positionVal, false);
        }
    }

    public void loadWindowGeometryFromConfig() {
        final Framework framework = Framework.getInstance();
        String maximisedStr = framework.getConfigVar(CONFIG_WINDOW_MAXIMISED, false);
        boolean maximised = ParseUtils.parseBoolean(maximisedStr, false);
        setExtendedState(maximised ? JFrame.MAXIMIZED_BOTH : JFrame.NORMAL);

        String widthStr = framework.getConfigVar(CONFIG_WINDOW_WIDTH, false);
        int width = ParseUtils.parseInt(widthStr, DEFAULT_WIDTH);

        String heightStr = framework.getConfigVar(CONFIG_WINDOW_HEIGHT, false);
        int height = ParseUtils.parseInt(heightStr, DEFAULT_HEIGHT);

        setSize(width, height);
    }

    public void saveWindowGeometryToConfig() {
        final Framework framework = Framework.getInstance();
        boolean maximised = (getExtendedState() & JFrame.MAXIMIZED_BOTH) != 0;
        framework.setConfigVar(CONFIG_WINDOW_MAXIMISED, Boolean.toString(maximised), false);
        framework.setConfigVar(CONFIG_WINDOW_WIDTH, Integer.toString(getWidth()), false);
        framework.setConfigVar(CONFIG_WINDOW_HEIGHT, Integer.toString(getHeight()), false);
    }

    public void createWork() {
        CreateWorkDialog dialog = new CreateWorkDialog(this);
        if (dialog.reveal()) {
            ModelDescriptor md = dialog.getSelectedModel();
            if (md == null) {
                DialogUtils.showError("Model type is not selected.");
                return;
            }
            try {
                VisualModelDescriptor vmd = md.getVisualModelDescriptor();
                if (vmd == null) {
                    DialogUtils.showError("Visual model is not defined for '" + md.getDisplayName() + "'.");
                    return;
                }
                MathModel mathModel = md.createMathModel();
                VisualModel visualModel = vmd.create(mathModel);
                ModelEntry me = new ModelEntry(md, visualModel);
                final Framework framework = Framework.getInstance();
                WorkspaceEntry we = framework.createWork(me, Path.empty(), null);
                we.setChanged(false);
            } catch (VisualModelInstantiationException e) {
                DialogUtils.showError(e.getMessage());
            }
        }
    }

    public boolean hasEditor(WorkspaceEntry we) {
        return weDockableMap.containsKey(we);
    }

    /**
     * Brings the editor of the work forward and makes it the current one, leaving the keyboard focus where it is
     * (e.g. in the Workspace panel); requestFocus also moves the focus into the editor.
     */
    public void showEditor(WorkspaceEntry we) {
        EditorPanelDockable editorPanelDockable = weDockableMap.get(we);
        if (editorPanelDockable == null) {
            return;
        }
        keepFocus = true;
        try {
            ContentPanel component = editorPanelDockable.getComponent();
            if (component.getParent() instanceof JTabbedPane tabbedPane) {
                tabbedPane.setSelectedComponent(component);
            }
            if (getEditor(editorPanelDockable) instanceof GraphEditorPanel editorPanel) {
                requestFocus(editorPanel);
            }
        } finally {
            keepFocus = false;
        }
    }

    public void requestFocus(WorkspaceEntry we) {
        GuiUtils.runOnEdt(() -> requestFocusOnEdt(we));
    }

    private void requestFocusOnEdt(WorkspaceEntry we) {
        EditorPanelDockable editorPanelDockable = weDockableMap.get(we);
        if (editorPanelDockable != null) {
            requestFocus(editorPanelDockable);
        }
    }

    public void requestFocus(EditorPanelDockable editorPanelDockable) {
        ContentPanel component = editorPanelDockable.getComponent();
        Container parent = component.getParent();
        if (parent instanceof JTabbedPane tabbedPane) {
            tabbedPane.setSelectedComponent(component);
        } else if (parent instanceof ScrollDockingPort dockingPort) {
            dockingPort.getRootPane().requestFocus();
        }
        GraphEditor editor = getEditor(editorPanelDockable);
        if (editor != null) {
            editor.requestFocus();
        }
    }

    public void requestFocus(GraphEditorPanel editor) {
        if (currentEditor != editor) {
            currentEditor = editor;
            currentEditor.updateToolsView();
            currentEditor.updatePropertyView();
            updateUtilityPanelDockableVisibility();

            WorkspaceEntry we = currentEditor.getWorkspaceEntry();
            menu.setMenuForWorkspaceEntry(we);
            workspacePanel.setSelectedWork(we);
            Framework.getInstance().updateJavaScript(we);
        }
        if (!keepFocus) {
            SwingUtilities.invokeLater(() -> {
                if (currentEditor != null) {
                    currentEditor.requestFocus();
                }
            });
        }
    }

    public void updateUtilityPanelDockableVisibility() {
        // While an editor is maximised, the panels are out of the dock tree but still docked: docking them again
        // would break the layout (e.g. on switching editors while maximising one of several tabs)
        if (weDockableMap.values().stream().anyMatch(PanelDockable::isMaximized)) {
            return;
        }
        // Show Tool controls unless empty, and Property editor unless empty while Tool controls are shown.
        // Change only panels that are not in the desired state, as opening/closing rebuilds the split tree.
        boolean showToolControls = !toolControlsPanel.isEmpty();
        boolean showPropertyEditor = !showToolControls || !propertyEditorPanel.isEmpty();
        boolean propertyEditorDocked = isDocked(propertyEditorDockable);
        // Tool controls are docked relative to the Property editor, so it is needed for displaying them
        if ((showPropertyEditor || showToolControls) && !propertyEditorDocked) {
            displayUtilityPanelDockable(propertyEditorDockable);
        }
        if (showToolControls && !isDocked(toolControlsDockable)) {
            displayUtilityPanelDockable(toolControlsDockable);
        }
        if (!showToolControls && isDocked(toolControlsDockable)) {
            closeUtilityPanelDockable(toolControlsDockable);
        }
        if (!showPropertyEditor && isDocked(propertyEditorDockable)) {
            closeUtilityPanelDockable(propertyEditorDockable);
        }
    }

    private boolean isDocked(UtilityPanelDockable utilityPanelDockable) {
        return SwingUtilities.isDescendingFrom(utilityPanelDockable.getComponent(), defaultDockingPort);
    }

    public void openWork() {
        JFileChooser fc = DialogUtils.createFileOpener("Open work file(s)", true, null);
        fc.setMultiSelectionEnabled(true);
        if (DialogUtils.showFileOpener(fc)) {
            final HashSet<WorkspaceEntry> newWorkspaceEntries = new HashSet<>();
            for (File file : fc.getSelectedFiles()) {
                WorkspaceEntry we = openWork(FileFilters.addWorkExtensionIfMissing(file));
                if (we != null) {
                    newWorkspaceEntries.add(we);
                }
            }
            // FIXME: Go through the newly open works and update their zoom,
            // in case tabs appeared and changed the viewport size.
            SwingUtilities.invokeLater(() -> {
                for (WorkspaceEntry we : newWorkspaceEntries) {
                    EditorPanelDockable editorPanelDockable = weDockableMap.get(we);
                    GraphEditor editor = getEditor(editorPanelDockable);
                    if (editor != null) {
                        editor.zoomFit();
                    }
                }
            });
        }
    }

    public WorkspaceEntry openWork(File file) {
        final Framework framework = Framework.getInstance();
        WorkspaceEntry we = null;
        if (FileUtils.checkFileReadability(file, "File access error")) {
            try {
                we = framework.loadWork(file);
                requestFocus(we);
                framework.setLastDirectory(file);
                framework.pushRecentFilePath(file);
                menu.updateRecentMenu();
            } catch (DeserialisationException e) {
                DialogUtils.showError("A problem was encountered while trying to load '"
                        + file.getPath() + "'.\n" + e.getMessage());
            }
        }
        return we;
    }

    public void mergeWork() {
        JFileChooser fc = DialogUtils.createFileOpener("Merge work file(s)", true, null);
        fc.setMultiSelectionEnabled(true);
        if (DialogUtils.showFileOpener(fc)) {
            for (File file : fc.getSelectedFiles()) {
                mergeWork(FileFilters.addWorkExtensionIfMissing(file));
            }
        }
    }

    public void mergeWork(File file) {
        if (currentEditor == null) {
            openWork(file);
        } else if (FileUtils.checkFileReadability(file, "File access error")) {
            try {
                final Framework framework = Framework.getInstance();
                WorkspaceEntry we = currentEditor.getWorkspaceEntry();
                framework.mergeWork(we, file);
            } catch (DeserialisationException e) {
                DialogUtils.showError("A problem was encountered while merging '" + file.getPath() + "'.\n"
                        + e.getMessage());
            }
        }
    }

    public void saveWork() {
        if (currentEditor != null) {
            saveWork(currentEditor.getWorkspaceEntry());
        } else {
            System.out.println("No editor in focus");
        }
    }

    public void saveWork(WorkspaceEntry we) {
        try {
            saveWorkOrCancel(we);
        } catch (OperationCancelledException ignored) {
            // Operation cancelled by the user
        }
    }

    public void saveWorkOrCancel(WorkspaceEntry we) throws OperationCancelledException {
        Workspace workspace = Framework.getInstance().getWorkspace();
        File file = workspace.getFile(we);
        if (FileUtils.isNonWritableFile(file)) {
            LogUtils.logWarning("File '" + file.getPath() + "' is not writable");
            String message = "The file of work '" + we.getTitle() + "' cannot be written";
            if (!DialogUtils.showConfirmWarning(message, ".\nSave to a different file?", "Save work", true)) {
                throw new OperationCancelledException();
            }
            saveWorkAsOrCancel(we);
        } else if ((file != null) && file.exists()) {
            saveWork(we, file);
        } else {
            saveWorkAsOrCancel(we);
        }
    }

    public void saveWorkAs() {
        if (currentEditor != null) {
            saveWorkAs(currentEditor.getWorkspaceEntry());
        } else {
            System.err.println("No editor in focus");
        }
    }

    public void saveWorkAs(WorkspaceEntry we) {
        try {
            saveWorkAsOrCancel(we);
        } catch (OperationCancelledException ignored) {
            // Operation cancelled by the user
        }
    }

    public void saveWorkAsOrCancel(WorkspaceEntry we) throws OperationCancelledException {
        saveWork(we, chooseSaveFileOrCancel(we));
    }

    private File chooseSaveFileOrCancel(WorkspaceEntry we) throws OperationCancelledException {
        Workspace workspace = Framework.getInstance().getWorkspace();
        File file = workspace.getFile(we);
        if (file == null) {
            file = new File(we.getFileName());
        }
        requestFocus(we);
        JFileChooser fc = DialogUtils.createFileSaver("Save work as", file, null);
        return DialogUtils.chooseValidSaveFileOrCancel(fc, null);
    }

    private void saveWork(WorkspaceEntry we, File file) {
        String error = saveWorkOrGetError(we, file);
        if (error != null) {
            DialogUtils.showError(error);
        }
    }

    private String saveWorkOrGetError(WorkspaceEntry we, File file) {
        if (we.getModelEntry() == null) {
            throw new RuntimeException(
                    "Cannot save workspace entry - it does not have an associated Workcraft model.");
        }
        if (FileUtils.isNonWritableFile(file)) {
            // The path would make the message too wide, so it goes to the log only
            LogUtils.logWarning("File '" + file.getPath() + "' is not writable");
            return "not a writable file";
        }
        String error = FileUtils.getFileWritabilityErrorOrNull(file);
        if (error == null) {
            Framework framework = Framework.getInstance();
            try {
                framework.saveWork(we, file);
                framework.setLastDirectory(file);
                framework.pushRecentFilePath(file);
                menu.updateRecentMenu();
            } catch (SerialisationException e) {
                error = e.getMessage();
            }
        }
        return error;
    }

    public void saveChangedWorks() {
        try {
            saveChangedWorksOrCancel();
        } catch (OperationCancelledException ignored) {
            // Operation cancelled by the user
        }
    }
    public void saveChangedWorksOrCancel() throws OperationCancelledException {
        saveChangedWorksOrCancel(weDockableMap.keySet(), false);
    }

    private void saveChangedWorksOrCancel(Collection<WorkspaceEntry> candidates, boolean closing)
            throws OperationCancelledException {

        Collection<WorkspaceEntry> wes = candidates.stream().filter(WorkspaceEntry::isChanged).toList();
        if (wes.size() == 1) {
            WorkspaceEntry we = wes.iterator().next();
            // Saving was asked for, so a single work is saved without asking again
            if (closing) {
                saveChangedWorkOrCancel(we);
            } else {
                saveWorkOrCancel(we);
            }
        } else if (wes.size() > 1) {
            SaveMultipleWorkDialog saveMultipleWorkDialog = new SaveMultipleWorkDialog(this);
            if (saveMultipleWorkDialog.reveal()) {
                saveWorksOrCancel(saveMultipleWorkDialog.getCheckedWorks(), closing);
            } else {
                throw new OperationCancelledException();
            }
        }
    }

    // Failures to save are reported in one message, rather than one dialog per work
    private void saveWorksOrCancel(Collection<WorkspaceEntry> wes, boolean closing)
            throws OperationCancelledException {

        Workspace workspace = Framework.getInstance().getWorkspace();
        Collection<String> errors = new ArrayList<>();
        try {
            for (WorkspaceEntry we : wes) {
                File file = workspace.getFile(we);
                File target = ((file != null) && file.exists()) ? file : chooseSaveFileOrCancel(we);
                String error = saveWorkOrGetError(we, target);
                if (error != null) {
                    errors.add("'" + we.getTitle() + "': " + error);
                }
            }
        } catch (OperationCancelledException e) {
            // Closing is cancelled anyway, so only report the failures
            reportSaveErrorsOrCancel(errors, false);
            throw e;
        }
        reportSaveErrorsOrCancel(errors, closing);
    }

    // When closing, the works that failed to save would lose their changes, so offer to cancel
    private static void reportSaveErrorsOrCancel(Collection<String> errors, boolean closing)
            throws OperationCancelledException {

        if (errors.isEmpty()) {
            return;
        }
        boolean single = errors.size() == 1;
        String message = single ? "Cannot save " + errors.iterator().next()
                : TextUtils.getTextWithBulletpoints("Cannot save " + errors.size() + " works", new ArrayList<>(errors));

        // The log gets all the works, the dialog only the first ones
        LogUtils.logError(message);
        String shortMessage = TextUtils.getHeadAndTail(message, MAX_LISTED_LINES, 0);
        if (!shortMessage.equals(message)) {
            shortMessage += DETAILS_IN_OUTPUT;
        }
        String question = single ? "\n\nClose without saving it?" : "\n\nClose without saving them?";
        if (!closing) {
            DialogUtils.showMessage(shortMessage, DialogUtils.ERROR_TITLE, JOptionPane.ERROR_MESSAGE, false);
        } else if (!DialogUtils.showConfirm(shortMessage, question, DialogUtils.ERROR_TITLE, false,
                JOptionPane.ERROR_MESSAGE, false)) {

            throw new OperationCancelledException();
        }
    }

    public void importFrom(Importer importer) {
        Format format = importer.getFormat();
        JFileChooser fc = DialogUtils.createFileOpener("Import model(s)", false, format);
        fc.setMultiSelectionEnabled(true);
        if (DialogUtils.showFileOpener(fc)) {
            for (File file : fc.getSelectedFiles()) {
                importFrom(importer, FileFilters.addImporterExtensionIfMissing(file, importer));
            }
        }
    }

    private void importFrom(Importer importer, File file) {
        if (FileUtils.checkFileReadability(file, "File access error")
                && FormatFileFilter.checkFileFormat(file, importer.getFormat())) {

            ImportTask importTask = new ImportTask(importer, file);
            BasicProgressMonitor<ImportOutput> monitor = new BasicProgressMonitor<>() {
                @Override
                public void isFinished(Result<? extends ImportOutput> result) {
                    super.isFinished(result);
                    SwingUtilities.invokeLater(() -> finishImport(result, file));
                }
            };

            Framework.getInstance().getTaskManager().queue(importTask, "Importing " + file.getName(), monitor);
        }
    }

    private void finishImport(Result<? extends ImportOutput> result, File file) {
        if (result.isSuccess()) {
            Framework framework = Framework.getInstance();
            ModelEntry me = result.getPayload().modelEntry();
            framework.saveDependencies(me);
            // Create work with desired name set by the importer
            Path<String> path = framework.getWorkspace().createWorkPath(Path.empty(), me.getDesiredName());
            WorkspaceEntry we = framework.createWork(me, path, result.getPayload().toOpen(), true);
            if (!result.getPayload().toOpen()) {
                framework.logWithoutEditor(we);
            }
            framework.setLastDirectory(FileUtils.getFileDirectory(file));
        } else if (result.isFailure()) {
            Throwable cause = result.getCause();
            DialogUtils.showError(cause instanceof DeserialisationException ? cause.getMessage() : cause.toString());
        }
    }

    public void export(Exporter exporter, WorkspaceEntry we) {
        Format format = exporter.getFormat();
        String title = "Export as " + format.getDescription();
        File file = new File(we.getFileName());
        JFileChooser fc = DialogUtils.createFileSaver(title, file, format);
        try {
            file = DialogUtils.chooseValidSaveFileOrCancel(fc, format);
            Model<?, ?> model = we.getModelEntry().getModel();
            ExportTask exportTask = new ExportTask(exporter, model, file, true);
            final TaskManager taskManager = Framework.getInstance().getTaskManager();
            String description = "Exporting " + format.getDescription();
            final TaskFailureNotifier monitor = new TaskFailureNotifier(description);
            // Track the export as using the work, so the user is asked before an exit or close cancels it
            taskManager.callForWork(we, () -> {
                taskManager.queue(exportTask, description, monitor);
                return null;
            });

            Framework.getInstance().setLastDirectory(fc.getCurrentDirectory());
        } catch (OperationCancelledException ignored) {
            // Operation cancelled by the user
        }
    }

    /**
     * Refresh the titles of all editors, e.g. when a work is opened, closed or saved under another name, as this may
     * change the labels of other works with the same file name.
     */
    public void refreshEditorTitles() {
        refreshWorkspaceEntryTitles(new ArrayList<>(weDockableMap.keySet()));
    }

    public void refreshWorkspaceEntryTitle(WorkspaceEntry we) {
        refreshWorkspaceEntryTitles(Collections.singleton(we));
    }

    private void refreshNotWritableMarks() {
        Collection<WorkspaceEntry> wes = Framework.getInstance().getWorkspace().getWorks().stream()
                .filter(WorkspaceEntry::updateNotWritable)
                .toList();

        if (!wes.isEmpty()) {
            refreshWorkspaceEntryTitles(wes);
        }
    }

    public void refreshWorkspaceEntryTitles(Collection<WorkspaceEntry> wes) {
        // Qualifiers of all works at once, as finding them per work takes quadratic time with many works
        Map<WorkspaceEntry, String> qualifiers = WorkspaceUtils.getLabelQualifiers();
        for (WorkspaceEntry we : wes) {
            EditorPanelDockable editorPanelDockable = weDockableMap.get(we);
            if ((editorPanelDockable != null) && !editorPanelDockable.isClosed()) {
                String title = we.getHtmlDetailedTitle(qualifiers.get(we));
                // The file may change without the title, e.g. Save As of an unchanged work to a file of the same name
                String toolTip = WorkspaceUtils.getFileHint(we);
                // Only a changed title or tooltip is updated, as updating every tab header is costly with many tabs
                if (!title.equals(editorPanelDockable.getTitle()) || !toolTip.equals(editorPanelDockable.getToolTip())) {
                    editorPanelDockable.setTitle(title);
                    editorPanelDockable.setToolTip(toolTip);
                    DockingUtils.updateHeader(editorPanelDockable);
                }
            }
        }
        // The Workspace panel shows the same titles (e.g. with details set by a tool)
        if (workspacePanel != null) {
            workspacePanel.refreshTitles();
        }
    }

    public void setPropertyEditorTitle(String title) {
        propertyEditorDockable.setTitle(title);
        DockingUtils.updateHeader(propertyEditorDockable);
    }

    public void setToolControlsTitle(String title) {
        toolControlsDockable.setTitle(title);
        DockingUtils.updateHeader(toolControlsDockable);
    }

    public GraphEditor getCurrentEditor() {
        return currentEditor;
    }

    public Toolbox getToolbox(final WorkspaceEntry we) {
        GraphEditor editor = getOrCreateEditor(we);
        return (editor == null) ? null : editor.getToolBox();
    }

    public Toolbox getCurrentToolbox() {
        GraphEditor editor = getCurrentEditor();
        return (editor == null) ? null : editor.getToolBox();
    }

    public void closeActiveEditor() {
        for (WorkspaceEntry we : weDockableMap.keySet()) {
            EditorPanelDockable editorPanelDockable = weDockableMap.get(we);
            ContentPanel contentPanel = (editorPanelDockable == null) ? null : editorPanelDockable.getComponent();
            if ((contentPanel != null) && (contentPanel.getContent() == currentEditor)) {
                // Closing removes the entry from the map, so stop iterating over it
                closeEditorPanelDockable(editorPanelDockable, true);
                break;
            }
        }
    }

    public void closeAllEditorPanelDockables() {
        TaskManager taskManager = Framework.getInstance().getTaskManager();
        // Closing the editors removes them from the map
        Collection<WorkspaceEntry> wes = new HashSet<>(weDockableMap.keySet());
        taskManager.holdResults(wes);
        try {
            confirmCancellingTasksOrCancel(wes, QUESTION_CLOSE_WITH_TASKS);
            saveChangedWorksOrCancel(weDockableMap.keySet(), true);
            // Unticked works are discarded, as their editors close without asking
            closeEditorPanelDockables();
        } catch (OperationCancelledException ignored) {
            // Operation cancelled by the user
        } finally {
            taskManager.releaseResults(wes);
        }
    }

    private void closeEditorPanelDockables() {
        Set<EditorPanelDockable> editorPanelDockables = new HashSet<>(weDockableMap.values());
        for (EditorPanelDockable editorPanelDockable : editorPanelDockables) {
            if (DockingManager.isMaximized(editorPanelDockable)) {
                togglePanelDockableMaximized(editorPanelDockable);
            }
        }
        // The titles are refreshed once at the end, as refreshing them after each editor takes quadratic time
        for (EditorPanelDockable editorPanelDockable : editorPanelDockables) {
            try {
                closeEditorPanelDockable(editorPanelDockable, false, false);
            } catch (ClassCastException ignored) {
                // FIXME: Flexdock may throw ClassCast exception when closing Workcraft.
            }
        }
        if (!weDockableMap.isEmpty()) {
            refreshEditorTitles();
        }
    }

    public void closeEditor(WorkspaceEntry we) {
        closeEditor(we, true);
    }

    /**
     * Close the editor of the work, which unloads it. When prompting, the user is asked about its running tasks and
     * unsaved changes, also for a work without an editor (e.g. closed in the workspace panel); otherwise changes are
     * discarded and tasks are cancelled.
     */
    public void closeEditor(WorkspaceEntry we, boolean prompt) {
        GuiUtils.runOnEdt(() -> closeEditorOnEdt(we, prompt));
    }

    private void closeEditorOnEdt(WorkspaceEntry we, boolean prompt) {
        EditorPanelDockable editorPanelDockable = weDockableMap.get(we);
        if (editorPanelDockable != null) {
            closeEditorPanelDockable(editorPanelDockable, prompt);
        } else if (prompt && (we != null) && (we.getWorkspacePath() != null)) {
            TaskManager taskManager = Framework.getInstance().getTaskManager();
            taskManager.holdResults(Collections.singleton(we));
            try {
                confirmCancellingTasksOrCancel(Collections.singleton(we), QUESTION_CLOSE_WITH_TASKS);
                saveChangedWorkOrCancel(we);
                Framework.getInstance().closeWork(we);
            } catch (OperationCancelledException ignored) {
                // Operation cancelled by the user
            } finally {
                taskManager.releaseResults(Collections.singleton(we));
            }
        }
    }

    public void undo() {
        if (currentEditor != null) {
            currentEditor.getWorkspaceEntry().undo();
            currentEditor.forceRedraw();
            currentEditor.requestFocus();
        }
    }

    public void redo() {
        if (currentEditor != null) {
            currentEditor.getWorkspaceEntry().redo();
            currentEditor.forceRedraw();
            currentEditor.requestFocus();
        }
    }

    public void cut() {
        if (currentEditor != null) {
            currentEditor.getWorkspaceEntry().cut();
            currentEditor.forceRedraw();
            currentEditor.requestFocus();
        }
    }

    public void copy() {
        if (currentEditor != null) {
            currentEditor.getWorkspaceEntry().copy();
            currentEditor.forceRedraw();
            currentEditor.requestFocus();
        }
    }

    public void paste() {
        if (currentEditor != null) {
            currentEditor.getWorkspaceEntry().paste();
            currentEditor.forceRedraw();
            currentEditor.requestFocus();
        }
    }

    public void delete() {
        if (currentEditor != null) {
            currentEditor.getWorkspaceEntry().delete();
            currentEditor.forceRedraw();
            currentEditor.requestFocus();
        }
    }

    public void selectAll() {
        if (currentEditor != null) {
            VisualModel visualModel = currentEditor.getWorkspaceEntry().getModelEntry().getVisualModel();
            visualModel.selectAll();
            currentEditor.requestFocus();
        }
    }

    public void selectNone() {
        if (currentEditor != null) {
            VisualModel visualModel = currentEditor.getWorkspaceEntry().getModelEntry().getVisualModel();
            visualModel.selectNone();
            currentEditor.requestFocus();
        }
    }

    public void selectInverse() {
        if (currentEditor != null) {
            VisualModel visualModel = currentEditor.getWorkspaceEntry().getModelEntry().getVisualModel();
            visualModel.selectInverse();
            currentEditor.requestFocus();
        }
    }

    public void editSettings() {
        SettingsEditorDialog dialog = new SettingsEditorDialog(this);
        if (dialog.reveal()) {
            Framework framework = Framework.getInstance();
            for (Settings settings : framework.getPluginManager().getSortedSettings()) {
                settings.apply();
            }
            framework.getWorkspace().trimHistories();
            if (currentEditor != null) {
                menu.setMenuForWorkspaceEntry(currentEditor.getWorkspaceEntry());
            }
            // Also refreshes the works list, which shows the same titles
            refreshEditorTitles();
            if (globalToolbar != null) {
                globalToolbar.refreshToggles();
            }
            updateLookAndFeel();
            outputLogPanel.updateUI();
        }
    }

    public void resetLayout() {
        if (DialogUtils.showConfirm("This will close all works and reset the GUI to the default layout",
                ".\n\nAre you sure you want to do this?", "Reset layout", false,
                JOptionPane.WARNING_MESSAGE, false)) {
            try {
                final Framework framework = Framework.getInstance();
                framework.shutdownGUI();
                File file = new File(Framework.UILAYOUT_FILE_PATH);
                if (file.exists() && !file.delete()) {
                    throw new RuntimeException("Unable to delete " + file.getAbsolutePath());
                }
                framework.startGUI();
            } catch (OperationCancelledException ignored) {
                // Operation cancelled by the user
            }
        }
    }

    public PropertyEditorPanel getPropertyEditorPanel() {
        return propertyEditorPanel;
    }

    public ToolControlsPanel getToolControlsPanel() {
        return toolControlsPanel;
    }

    /**
     * Fills the model and tool controls toolbars for the editor's toolbox and its selected tool, or empties them
     * if the toolbox is null. The only place where the toolbars change while shown.
     */
    public void updateToolbars(Toolbox toolbox, GraphEditor editor) {
        modelToolbar.removeAll();
        controlToolbar.removeAll();
        if (toolbox != null) {
            toolbox.setToolsForModel(modelToolbar);
            GraphEditorTool selectedTool = toolbox.getSelectedTool();
            if (selectedTool != null) {
                selectedTool.updateControlsToolbar(controlToolbar, editor);
            }
        }
        // Swing does not lay out or repaint a shown container when its children change: without this the removed
        // buttons stay painted and the new ones get no mouse events until something else triggers a layout
        for (JToolBar toolbar : new JToolBar[] {modelToolbar, controlToolbar}) {
            toolbar.revalidate();
            toolbar.repaint();
        }
    }

    public WorkspacePanel getWorkspacePanel() {
        return workspacePanel;
    }

}
