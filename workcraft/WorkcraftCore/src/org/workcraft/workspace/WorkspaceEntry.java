package org.workcraft.workspace;

import org.workcraft.Framework;
import org.workcraft.dom.Container;
import org.workcraft.dom.Node;
import org.workcraft.dom.visual.VisualModel;
import org.workcraft.dom.visual.VisualModelTransformer;
import org.workcraft.dom.visual.VisualNode;
import org.workcraft.dom.visual.VisualTransformableNode;
import org.workcraft.exceptions.DeserialisationException;
import org.workcraft.exceptions.SerialisationException;
import org.workcraft.gui.MainWindow;
import org.workcraft.gui.MainWindowActions;
import org.workcraft.gui.tools.GraphEditor;
import org.workcraft.gui.workspace.Path;
import org.workcraft.observation.*;
import org.workcraft.plugins.builtin.settings.EditorCommonSettings;
import org.workcraft.utils.ColorUtils;
import org.workcraft.utils.DialogUtils;
import org.workcraft.utils.FileUtils;
import org.workcraft.utils.GuiUtils;
import org.workcraft.utils.Hierarchy;
import org.workcraft.utils.TextUtils;
import org.workcraft.utils.WorkUtils;
import org.workcraft.utils.WorkspaceUtils;

import java.awt.Color;
import java.awt.geom.Point2D;
import java.io.File;
import java.util.*;

public class WorkspaceEntry implements ObservableState {

    private static final Point2D DEFAULT_PASTE_OFFSET = new Point2D.Double(1.0, 1.0);
    public static final String CHANGED_MARK = "*";
    public static final String NOT_WRITABLE_MARK = "!*";
    public static final Color NOT_WRITABLE_MARK_COLOR = new Color(200, 0, 0);

    private final Map<String, Resource> resources = new HashMap<>();
    private ModelEntry modelEntry = null;
    private boolean changed = true;
    private boolean notWritable = false;

    private boolean canSelect = true;
    private boolean canModify = true;
    private boolean canCopy = true;

    private final MementoManager history = new MementoManager(WorkspaceEntry::getUndoDepth);
    private Resource capturedMemento = null;
    private Resource savedMemento = null;

    private VisualNode templateNode = null;
    private VisualNode defaultNode = null;

    private Point2D pastePosition = null;
    private String details = null;
    private boolean temporary = false;
    private WorkspaceEntry parentWork = null;
    private File detachedFile = null;
    private String detachedTitle = null;

    public void setChanged(boolean changed) {
        if (this.changed != changed) {
            this.changed = changed;
            if (!changed) {
                savedMemento = null;
            }
            updateNotWritable();
            // A work that is not in the workspace has nothing to show there
            if (getWorkspacePath() != null) {
                Framework framework = Framework.getInstance();
                framework.getWorkspace().fireEntryChanged(this);
                MainWindow mainWindow = framework.getMainWindow();
                if (mainWindow != null) {
                    GuiUtils.runOnEdtLater(() -> mainWindow.refreshWorkspaceEntryTitle(this));
                }
            }
        }
    }

    public boolean isChanged() {
        return changed;
    }

    public boolean isNotWritable() {
        return notWritable;
    }

    /**
     * Re-checks whether the work is changed but its file cannot be written, which may change outside Workcraft.
     * The result is kept for getTitleMark, as titles are painted too often to check the file each time. Returns
     * whether the result changed.
     */
    public boolean updateNotWritable() {
        boolean value = false;
        if (changed && !temporary && (getWorkspacePath() != null)) {
            File file = Framework.getInstance().getWorkspace().getFile(this);
            value = FileUtils.isNonWritableFile(file);
        }
        boolean result = notWritable != value;
        notWritable = value;
        return result;
    }

    public boolean isTemporary() {
        return temporary;
    }

    public void setTemporary(boolean temporary) {
        this.temporary = temporary;
    }

    public ModelEntry getModelEntry() {
        return modelEntry;
    }

    public Collection<Resource> getResources() {
        return new ArrayList<>(resources.values());
    }

    public Resource addResource(Resource resource) {
        return resources.put(resource.getName(), resource);
    }

    public Resource getResource(String name) {
        return resources.get(name);
    }

    public Resource removeResource(String name) {
        return resources.remove(name);
    }

    private final StateObserver modelObserver = new StateObserver() {
        @Override
        public void notify(StateEvent e) {
            if (e instanceof ModelModifiedEvent) {
                setChanged(true);
            }
            observableState.sendNotification(e);
        }
    };

    public void setModelEntry(ModelEntry modelEntry) {
        if (this.modelEntry != null) {
            if (this.modelEntry.isVisual()) {
                this.modelEntry.getVisualModel().removeObserver(modelObserver);
            }
        }
        this.modelEntry = modelEntry;

        observableState.sendNotification(new StateEvent() {
            @Override
            public Object getSender() {
                return this;
            }
        });

        if (this.modelEntry.isVisual()) {
            this.modelEntry.getVisualModel().addObserver(modelObserver);
        }
    }

    public String getModelTitle() {
        return getModelEntry().getModel().getTitle();
    }

    /**
     * Work that is not added to the workspace, e.g. to read or update a file without showing it. Its title and file
     * come from the given file, and it is unchanged until edited. It can be attached later by Workspace.attachWork.
     */
    public static WorkspaceEntry createDetached(File file, ModelEntry modelEntry, Collection<Resource> resources) {
        WorkspaceEntry result = new WorkspaceEntry();
        result.detachedFile = file;
        result.setModelEntry(modelEntry);
        resources.forEach(result::addResource);
        result.changed = false;
        return result;
    }

    /**
     * Work without a file that is not added to the workspace, e.g. a model derived from others for the time of a
     * task. It has the given title and is unchanged until edited. It can be attached later under a workspace path by
     * Workspace.attachWork.
     */
    public static WorkspaceEntry createDetached(String title, ModelEntry modelEntry) {
        WorkspaceEntry result = new WorkspaceEntry();
        result.detachedTitle = title;
        result.setModelEntry(modelEntry);
        result.changed = false;
        return result;
    }

    /**
     * File of a detached work, or null for a work in the workspace, whose file is held by the workspace only (and for
     * a detached work without a file).
     */
    public File getDetachedFile() {
        return detachedFile;
    }

    void clearDetached() {
        detachedFile = null;
        detachedTitle = null;
    }

    /**
     * The work this one is shown as part of, e.g. the work that temporary works were derived from; null if none.
     * Set when the work is attached (see Workspace.attachWork) and cleared when it is removed.
     */
    public WorkspaceEntry getParentWork() {
        return parentWork;
    }

    void setParentWork(WorkspaceEntry value) {
        parentWork = value;
    }

    /**
     * Saves a detached work into the file, which becomes its file (as Save As does for a work in the workspace).
     */
    public void saveDetached(File file) throws SerialisationException {
        if (getWorkspacePath() != null) {
            throw new IllegalStateException("Work '" + getTitle() + "' is in the workspace, which holds its file");
        }
        WorkUtils.saveModel(modelEntry, getResources(), file);
        detachedFile = file;
        setChanged(false);
    }

    public String getTitle() {
        Path<String> workspacePath = getWorkspacePath();
        String node = (workspacePath != null) ? workspacePath.getNode()
                : (detachedFile != null) ? detachedFile.getName() : detachedTitle;

        if (node == null) {
            return null;
        }
        int extensionIndex = node.lastIndexOf(FileFilters.DOCUMENT_EXTENSION);
        if (extensionIndex < 0) {
            return node;
        }
        return node.substring(0, extensionIndex);
    }

    public void setDetails(String value) {
        details = value;
    }

    public void clearDetails() {
        setDetails(null);
    }

    public String getDetails() {
        return details == null ? "" : " : " + details;
    }

    public String getHtmlDetailedTitle() {
        return getHtmlDetailedTitle(WorkspaceUtils.getLabelQualifier(this));
    }

    /**
     * As getHtmlDetailedTitle, with the label qualifier found already (see WorkspaceUtils.getLabelQualifiers).
     */
    public String getHtmlDetailedTitle(String qualifier) {
        return "<html>" + getHtmlTitleMark() + getHtmlDetailedLabel(qualifier) + "</html>";
    }

    /**
     * Mark before the title: an asterisk for a changed work, or an exclamation mark and asterisk if its file cannot be written,
     * otherwise empty. A temporary work is not meant to be saved, so its changes do not matter; its name is dimmed
     * instead (see getHtmlDetailedLabel).
     */
    public String getTitleMark() {
        if (!isChanged() || temporary) {
            return "";
        }
        return notWritable ? NOT_WRITABLE_MARK : CHANGED_MARK;
    }

    /**
     * As getTitleMark, for HTML labels, with the mark of a work that cannot be written in red to stand out.
     */
    public String getHtmlTitleMark() {
        String mark = getTitleMark();
        return (notWritable && !mark.isEmpty()) ? getHtmlNotWritableMark() : mark;
    }

    public static String getHtmlNotWritableMark() {
        return "<font color='" + ColorUtils.getHexRGB(NOT_WRITABLE_MARK_COLOR) + "'>" + NOT_WRITABLE_MARK + "</font>";
    }

    /**
     * The detailed title without the mark and the html tags, for views that show the mark apart.
     */
    public String getHtmlDetailedLabel() {
        return getHtmlDetailedLabel(WorkspaceUtils.getLabelQualifier(this));
    }

    /**
     * As getHtmlDetailedLabel, with the label qualifier found already (see WorkspaceUtils.getLabelQualifiers).
     */
    public String getHtmlDetailedLabel(String qualifier) {
        String suffix = getModelTypeSuffix();
        // File name rather than title, with a dimmed directory path telling apart works of the same file name
        // A temporary work is dimmed as a whole, rather than marked, so that details following the title stand out
        String name = WorkspaceUtils.getLabelName(this);
        String label = temporary ? GuiUtils.getDimmedHtml(name) : TextUtils.escapeHtml(name);
        if (qualifier != null) {
            label = GuiUtils.getDimmedHtml(qualifier + "/") + label;
        }
        return label + getDetails() + suffix;
    }

    private String getModelTypeSuffix() {
        VisualModel model = getModelEntry().getVisualModel();
        if (model == null) {
            return "";
        }
        return switch (EditorCommonSettings.getTitleStyle()) {
            case LONG -> " " + GuiUtils.getDimmedHtml("- " + model.getDisplayName());
            case SHORT -> " " + GuiUtils.getDimmedHtml("[" + model.getShortName() + "]");
            default -> "";
        };
    }

    public String getFileName() {
        String fileName = getTitle();
        if ((fileName == null) || fileName.isEmpty()) {
            fileName = "Untitled";
        }
        return fileName
                .replace('\\', '_')
                .replace('/', '_')
                .replace(':', '_')
                .replace('"', '_')
                .replace('<', '_')
                .replace('>', '_')
                .replace('|', '_');
    }

    public Path<String> getWorkspacePath() {
        return Framework.getInstance().getWorkspace().getPath(this);
    }

    private final ObservableStateImpl observableState = new ObservableStateImpl();

    @Override
    public void addObserver(StateObserver obs) {
        observableState.addObserver(obs);
    }

    @Override
    public void removeObserver(StateObserver obs) {
        observableState.removeObserver(obs);
    }

    @Override
    public void sendNotification(StateEvent e) {
        observableState.sendNotification(e);
    }

    public void updateActionState() {
        GuiUtils.runOnEdtLater(this::updateActionStateOnEdt);
    }

    private void updateActionStateOnEdt() {
        MainWindowActions.MERGE_WORK_ACTION.setEnabled(canModify);
        MainWindowActions.EDIT_UNDO_ACTION.setEnabled(canModify && history.canUndo());
        MainWindowActions.EDIT_REDO_ACTION.setEnabled(canModify && history.canRedo());
        MainWindowActions.EDIT_CUT_ACTION.setEnabled(canModify && canSelect && canCopy);
        MainWindowActions.EDIT_COPY_ACTION.setEnabled(canModify && canSelect && canCopy);
        MainWindowActions.EDIT_PASTE_ACTION.setEnabled(canModify && canSelect && canCopy);
        MainWindowActions.EDIT_DELETE_ACTION.setEnabled(canModify && canSelect);
        MainWindowActions.EDIT_SELECT_ALL_ACTION.setEnabled(canModify && canSelect);
        MainWindowActions.EDIT_SELECT_INVERSE_ACTION.setEnabled(canModify && canSelect);
        MainWindowActions.EDIT_SELECT_NONE_ACTION.setEnabled(canModify && canSelect);
        MainWindow mainWindow = Framework.getInstance().getMainWindow();
        if (mainWindow != null) {
            mainWindow.updateMainMenuState(canModify);
        }
    }

    public void setCanModify(boolean canModify) {
        this.canModify = canModify;
        updateActionState();
    }

    public void setCanSelect(boolean canSelect) {
        this.canSelect = canSelect;
        updateActionState();
    }

    public void setCanCopy(boolean canCopy) {
        this.canCopy = canCopy;
        updateActionState();
    }

    public void captureMemento() {
        capturedMemento = WorkUtils.mementoModel(modelEntry);
        if (!changed) {
            savedMemento = capturedMemento;
        }
    }

    public void uncaptureMemento() {
        capturedMemento = null;
    }

    public void cancelMemento() {
        if (capturedMemento != null) {
            setModelEntry(WorkUtils.loadModel(capturedMemento));
            setChanged(savedMemento != capturedMemento);
            capturedMemento = null;
        }
    }

    public void saveMemento() {
        Resource currentMemento = capturedMemento;
        capturedMemento = null;
        if ((currentMemento == null) && (getUndoDepth() == 0)) {
            // Without undo history the snapshot would be dropped at once, and it is costly for large models
            history.clearRedo();
            updateActionState();
            return;
        }
        if (currentMemento == null) {
            currentMemento = WorkUtils.mementoModel(modelEntry);
        }
        if (!changed) {
            savedMemento = currentMemento;
        }
        history.pushUndo(currentMemento);
        history.clearRedo();
        updateActionState();
    }

    /**
     * Depth of undo/redo history in use. Undo is only available in the GUI, so without it no history is kept; the
     * setting itself is left unchanged, as it is saved into the config file.
     */
    private static int getUndoDepth() {
        return Framework.getInstance().isInGuiMode() ? EditorCommonSettings.getUndoDepth() : 0;
    }

    public void trimHistory() {
        history.trim(getUndoDepth());
        MainWindow mainWindow = Framework.getInstance().getMainWindow();
        GraphEditor editor = (mainWindow == null) ? null : mainWindow.getCurrentEditor();
        // Undo and redo actions show the state of the current work only
        if ((editor != null) && (editor.getWorkspaceEntry() == this)) {
            updateActionState();
        }
    }

    public void undo() {
        if (history.canUndo()) {
            Resource undoMemento = history.pullUndo();
            if (undoMemento != null) {
                Resource currentMemento = WorkUtils.mementoModel(modelEntry);
                if (!changed) {
                    savedMemento = currentMemento;
                }
                history.pushRedo(currentMemento);
                setModelEntry(WorkUtils.loadModel(undoMemento));
                setChanged(undoMemento != savedMemento);
            }
        }
        updateActionState();
    }

    public void redo() {
        if (history.canRedo()) {
            Resource redoMemento = history.pullRedo();
            if (redoMemento != null) {
                Resource currentMemento = WorkUtils.mementoModel(modelEntry);
                if (!changed) {
                    savedMemento = currentMemento;
                }
                history.pushUndo(currentMemento);
                setModelEntry(WorkUtils.loadModel(redoMemento));
                setChanged(redoMemento != savedMemento);
            }
        }
        updateActionState();
    }

    public void insert(ModelEntry me) {
        try {
            Resource currentMemento = WorkUtils.mementoModel(modelEntry);
            Resource insertMemento = WorkUtils.mementoModel(me);
            ModelEntry result = WorkUtils.loadModel(currentMemento.toStream(), insertMemento.toStream());
            saveMemento();
            setModelEntry(result);
            setChanged(true);
        } catch (DeserialisationException e) {
            DialogUtils.showError(e.getMessage());
        }
    }

    public void copy() {
        VisualModel model = modelEntry.getVisualModel();
        if (!model.getSelection().isEmpty()) {
            captureMemento();
            try {
                model.beforeCopy();
                // Remember the current level, selected nodes, and then jump to the root level.
                Container currentLevel = model.getCurrentLevel();
                Collection<VisualNode> selectedNodes = new HashSet<>(model.getSelection());
                model.setCurrentLevel(model.getRoot());
                // Starting from the root, delete irrelevant containers and ungroup the containers of the selected nodes.
                for (Node container : Hierarchy.getPath(currentLevel)) {
                    if ((container != model.getRoot()) && (container instanceof VisualNode)) {
                        model.select((VisualNode) container);
                        model.selectInverse();
                        model.deleteSelection();
                        model.select((VisualNode) container);
                        model.ungroupSelection();
                    }
                }
                // Now the selected nodes should be at the root level; delete everything except the selected nodes.
                model.select(selectedNodes);
                model.selectInverse();
                model.deleteSelection();
                // Save the remaining nodes to clipboard.
                final Framework framework = Framework.getInstance();
                framework.clipboard = WorkUtils.mementoModel(modelEntry);
            } finally {
                cancelMemento();
            }
        }
    }

    public void cut() {
        copy();
        delete();
    }

    public void paste() {
        final Framework framework = Framework.getInstance();
        if (framework.clipboard != null) {
            try {
                Resource memento = WorkUtils.mementoModel(modelEntry);
                ModelEntry me = WorkUtils.loadModel(memento.toStream(), framework.clipboard.toStream());

                VisualModel model = me.getVisualModel();
                Point2D offset = getPasteOffset(model);
                if (offset != null) {
                    VisualModelTransformer.translateSelection(model, offset.getX(), offset.getY());
                }

                model.afterPaste();
                saveMemento();
                setModelEntry(me);
                setChanged(true);
            } catch (DeserialisationException e) {
                DialogUtils.showError(e.getMessage());
            }
        }
    }

    private Point2D getPasteOffset(VisualModel model) {
        Point2D result = null;
        if (pastePosition != null) {
            Point2D pos = getSelectionPivotPosition(model);
            if (pos != null) {
                double dx = pastePosition.getX() - pos.getX();
                double dy = pastePosition.getY() - pos.getY();
                result = new Point2D.Double(dx, dy);
            }
        }
        if (result == null) {
            result = DEFAULT_PASTE_OFFSET;
        }
        return result;
    }

    private Point2D getSelectionPivotPosition(VisualModel model) {
        Point2D result = null;
        for (VisualNode node : model.getSelection()) {
            if (node instanceof VisualTransformableNode) {
                Point2D pos = ((VisualTransformableNode) node).getRootSpacePosition();
                if ((result == null) || (result.getY() > pos.getY())) {
                    result = pos;
                }
            }
        }
        return result;
    }

    public void delete() {
        VisualModel model = modelEntry.getVisualModel();
        if (!model.getSelection().isEmpty()) {
            saveMemento();
            model.deleteSelection();
            setChanged(true);
        }
    }

    public void setTemplateNode(VisualNode value) {
        if (templateNode != value) {
            templateNode = value;
            VisualModel visualModel = getModelEntry().getVisualModel();
            visualModel.sendNotification(new SelectionChangedEvent(visualModel, null));
        }
    }

    public VisualNode getTemplateNode() {
        return templateNode;
    }

    public void setDefaultNode(VisualNode node) {
        defaultNode = node;
    }

    public VisualNode getDefaultNode() {
        return defaultNode;
    }

    public void setPastePosition(Point2D pastePosition) {
        this.pastePosition = pastePosition;
    }

}
