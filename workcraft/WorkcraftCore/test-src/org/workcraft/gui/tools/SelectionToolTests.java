package org.workcraft.gui.tools;

import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.lang.reflect.Proxy;

import javax.swing.JPanel;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.workcraft.dom.Node;
import org.workcraft.dom.visual.MockVisualModel;
import org.workcraft.dom.visual.VisualGroup;
import org.workcraft.dom.visual.VisualModel;
import org.workcraft.dom.visual.VisualNode;
import org.workcraft.dom.visual.VisualPage;
import org.workcraft.gui.events.GraphEditorKeyEvent;
import org.workcraft.utils.DesktopApi;

class SelectionToolTests {

    private static final int MENU = DesktopApi.getMenuKeyMask() == ActionEvent.META_MASK
            ? InputEvent.META_DOWN_MASK : InputEvent.CTRL_DOWN_MASK;

    private static final int GROUP = MENU;
    private static final int PAGE = MENU | InputEvent.ALT_DOWN_MASK;
    private static final int UNGROUP = MENU | InputEvent.SHIFT_DOWN_MASK;

    private static SelectionTool createTool(boolean enableGrouping, boolean enablePaging) {
        // No work behind the editor, so skip the undo mementos
        return new SelectionTool(enableGrouping, enablePaging, true, true) {
            @Override
            public void beforeSelectionModification(GraphEditor editor) {
            }

            @Override
            public void afterSelectionModification(GraphEditor editor) {
            }
        };
    }

    private static VisualModel createModel() {
        VisualModel model = new MockVisualModel();
        VisualGroup node = new VisualGroup();
        model.getRoot().add(node);
        model.addToSelection(node);
        return model;
    }

    private static VisualNode press(SelectionTool tool, VisualModel model, int keyCode, int modifiers) {
        GraphEditor editor = (GraphEditor) Proxy.newProxyInstance(Thread.currentThread().getContextClassLoader(),
                new Class<?>[] {GraphEditor.class},
                (proxy, method, args) -> "getModel".equals(method.getName()) ? model : null);

        KeyEvent event = new KeyEvent(new JPanel(), KeyEvent.KEY_PRESSED, 0, modifiers, keyCode,
                KeyEvent.CHAR_UNDEFINED);

        tool.keyPressed(new GraphEditorKeyEvent(editor, event));
        return (VisualNode) model.getRoot().getChildren().iterator().next();
    }

    private static boolean isGroup(Node node) {
        return (node instanceof VisualGroup) && !(node instanceof VisualPage) && !node.getChildren().isEmpty();
    }

    @Test
    void testGroupingAndPaging() {
        SelectionTool tool = createTool(true, true);
        VisualModel model = createModel();

        Assertions.assertFalse(isGroup(press(tool, model, KeyEvent.VK_H, GROUP)));
        Assertions.assertFalse(isGroup(press(tool, model, KeyEvent.VK_G, 0)));

        VisualNode grouped = press(tool, model, KeyEvent.VK_G, GROUP);

        Assertions.assertTrue(isGroup(grouped));

        model.select(grouped);
        VisualNode ungrouped = press(tool, model, KeyEvent.VK_G, UNGROUP);

        Assertions.assertFalse(isGroup(ungrouped));
        Assertions.assertInstanceOf(VisualPage.class, press(tool, model, KeyEvent.VK_G, PAGE));
    }

    @Test
    void testGroupingOnly() {
        SelectionTool tool = createTool(true, false);
        VisualModel model = createModel();
        VisualNode grouped = press(tool, model, KeyEvent.VK_G, GROUP);

        Assertions.assertTrue(isGroup(grouped));

        model.select(grouped);
        VisualNode ungrouped = press(tool, model, KeyEvent.VK_G, UNGROUP);

        Assertions.assertFalse(isGroup(ungrouped));
        Assertions.assertFalse(press(tool, model, KeyEvent.VK_G, PAGE) instanceof VisualPage);
    }

    @Test
    void testPagingOnly() {
        SelectionTool tool = createTool(false, true);
        VisualModel model = createModel();

        Assertions.assertFalse(isGroup(press(tool, model, KeyEvent.VK_G, GROUP)));

        VisualNode page = press(tool, model, KeyEvent.VK_G, PAGE);

        Assertions.assertInstanceOf(VisualPage.class, page);

        model.select(page);

        Assertions.assertFalse(press(tool, model, KeyEvent.VK_G, UNGROUP) instanceof VisualPage);
    }

    @Test
    void testNeither() {
        SelectionTool tool = createTool(false, false);
        VisualModel model = createModel();
        Node node = model.getRoot().getChildren().iterator().next();

        Assertions.assertFalse(isGroup(press(tool, model, KeyEvent.VK_G, GROUP)));
        Assertions.assertFalse(press(tool, model, KeyEvent.VK_G, PAGE) instanceof VisualPage);
        Assertions.assertSame(node, press(tool, model, KeyEvent.VK_G, UNGROUP));
    }

}
