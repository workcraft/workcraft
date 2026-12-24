package org.workcraft.utils;

import org.workcraft.commands.AbstractLayoutCommand;
import org.workcraft.dom.visual.VisualComponent;
import org.workcraft.dom.visual.VisualModel;
import org.workcraft.dom.visual.VisualNode;
import org.workcraft.exceptions.LayoutException;
import org.workcraft.observation.ModelModifiedEvent;
import org.workcraft.observation.StateObserver;
import org.workcraft.plugins.builtin.commands.DotLayoutCommand;
import org.workcraft.plugins.builtin.commands.RandomLayoutCommand;
import org.workcraft.plugins.builtin.settings.EditorCommonSettings;
import org.workcraft.workspace.WorkspaceEntry;

import javax.swing.*;

public final class LayoutUtils {

    // Order of the buttons in the question about a large model
    private static final int FULL_LAYOUT = 0;
    private static final int QUICK_LAYOUT = 1;
    private static final int NO_LAYOUT = 2;

    private LayoutUtils() {
    }

    public static boolean attemptLayout(WorkspaceEntry we) {
        return attemptLayout(we.getModelEntry().getVisualModel());
    }

    public static boolean attemptLayout(VisualModel visualModel) {
        return attemptLayout(visualModel, true);
    }

    /**
     * Lays out the model, asking first if it is large.
     *
     * @param toOpen whether the model is opened in editor after the layout; false if it is only saved or already open
     * @return false if the user chose no layout, then a model to open should not be opened
     */
    public static boolean attemptLayout(VisualModel visualModel, boolean toOpen) {
        int answer = askLayout(visualModel, toOpen);
        if (answer != NO_LAYOUT) {
            layout(visualModel, answer == FULL_LAYOUT);
        }
        return answer != NO_LAYOUT;
    }

    private static int askLayout(VisualModel visualModel, boolean toOpen) {
        int nodeCount = Hierarchy.getDescendantsOfType(visualModel.getRoot(), VisualNode.class).size();
        if (nodeCount <= EditorCommonSettings.getLargeModelSize()) {
            return FULL_LAYOUT;
        }
        String title = visualModel.getTitle();
        String message = (title.isEmpty() ? "The model" : "Model '" + title + "'")
                + " is large (" + nodeCount + " elements), so its full layout may take a while.";

        return DialogUtils.showChoice(message, "Graph layout", QUICK_LAYOUT, JOptionPane.QUESTION_MESSAGE,
                "Full layout", "Quick layout", toOpen ? "Without editor" : "No layout");
    }

    private static void layout(VisualModel visualModel, boolean useBestLayouter) {
        // FIXME: Send notification to components, so their dimensions are updated before layout.
        for (VisualComponent component : Hierarchy.getDescendantsOfType(visualModel.getRoot(), VisualComponent.class)) {
            if (component instanceof StateObserver) {
                ((StateObserver) component).notify(new ModelModifiedEvent(visualModel));
            }
        }
        AbstractLayoutCommand layoutCommand = useBestLayouter
                ? visualModel.getBestLayouter()
                : visualModel.getFallbackLayouter();

        if (layoutCommand == null) {
            layoutCommand = new DotLayoutCommand();
        }
        try {
            layoutCommand.layout(visualModel);
        } catch (LayoutException e) {
            new RandomLayoutCommand().layout(visualModel);
        }
    }

}
