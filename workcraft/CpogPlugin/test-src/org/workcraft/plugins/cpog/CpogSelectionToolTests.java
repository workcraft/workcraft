package org.workcraft.plugins.cpog;

import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.JToolBar;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.workcraft.Framework;
import org.workcraft.dom.Node;
import org.workcraft.gui.events.GraphEditorKeyEvent;
import org.workcraft.gui.tools.GraphEditor;
import org.workcraft.plugins.cpog.tools.CpogSelectionTool;
import org.workcraft.utils.DesktopApi;
import org.workcraft.utils.WorkspaceUtils;
import org.workcraft.workspace.ModelEntry;
import org.workcraft.workspace.WorkspaceEntry;

class CpogSelectionToolTests {

    private static final int MENU = DesktopApi.getMenuKeyMask() == ActionEvent.META_MASK
            ? InputEvent.META_DOWN_MASK : InputEvent.CTRL_DOWN_MASK;

    @BeforeAll
    static void init() {
        Framework.getInstance().init();
    }

    private static void press(CpogSelectionTool tool, WorkspaceEntry we, int keyCode, int modifiers) {
        VisualCpog cpog = WorkspaceUtils.getAs(we, VisualCpog.class);
        GraphEditor editor = (GraphEditor) Proxy.newProxyInstance(Thread.currentThread().getContextClassLoader(),
                new Class<?>[] {GraphEditor.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getModel" -> cpog;
                    case "getWorkspaceEntry" -> we;
                    default -> null;
                });

        KeyEvent event = new KeyEvent(new JPanel(), KeyEvent.KEY_PRESSED, 0, modifiers, keyCode,
                KeyEvent.CHAR_UNDEFINED);

        tool.keyPressed(new GraphEditorKeyEvent(editor, event));
    }

    private static WorkspaceEntry createWork() {
        VisualCpog cpog = new VisualCpog(new Cpog());
        VisualVertex vertex = cpog.createVisualVertex(cpog.getRoot());
        WorkspaceEntry we = Framework.getInstance().createWork(new ModelEntry(new CpogDescriptor(), cpog), null);
        // Creating the work clears the selection
        cpog.select(vertex);
        return we;
    }

    private static Node getRootChild(WorkspaceEntry we) {
        return WorkspaceUtils.getAs(we, VisualCpog.class).getRoot().getChildren().iterator().next();
    }

    @Test
    void testGroupShortcut() {
        WorkspaceEntry we = createWork();
        press(new CpogSelectionTool(), we, KeyEvent.VK_G, MENU);

        Assertions.assertInstanceOf(VisualScenario.class, getRootChild(we));
    }

    @Test
    void testScenarioShortcut() {
        WorkspaceEntry we = createWork();
        // Undo history is not kept headless, so check the undo step is recorded around the change
        List<String> steps = new ArrayList<>();
        CpogSelectionTool tool = new CpogSelectionTool() {
            @Override
            public void beforeSelectionModification(GraphEditor editor) {
                steps.add("before " + getRootChild(we).getClass().getSimpleName());
                super.beforeSelectionModification(editor);
            }

            @Override
            public void afterSelectionModification(GraphEditor editor) {
                super.afterSelectionModification(editor);
                steps.add("after " + getRootChild(we).getClass().getSimpleName());
            }
        };

        press(tool, we, KeyEvent.VK_G, MENU | InputEvent.ALT_DOWN_MASK);

        Assertions.assertEquals(List.of("before VisualVertex", "after VisualScenarioPage"), steps);
    }

    @Test
    void testOtherKeys() {
        WorkspaceEntry we = createWork();
        CpogSelectionTool tool = new CpogSelectionTool();
        press(tool, we, KeyEvent.VK_G, InputEvent.ALT_DOWN_MASK);
        press(tool, we, KeyEvent.VK_G, MENU | InputEvent.ALT_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK);
        press(tool, we, KeyEvent.VK_H, MENU | InputEvent.ALT_DOWN_MASK);

        Assertions.assertInstanceOf(VisualVertex.class, getRootChild(we));

        WorkspaceUtils.getAs(we, VisualCpog.class).selectNone();
        press(tool, we, KeyEvent.VK_G, MENU | InputEvent.ALT_DOWN_MASK);

        Assertions.assertInstanceOf(VisualVertex.class, getRootChild(we));
    }

    @Test
    void testToolbar() {
        JToolBar toolbar = new JToolBar();
        new CpogSelectionTool().updateControlsToolbar(toolbar, null);
        JButton groupButton = (JButton) toolbar.getComponent(0);
        JButton scenarioButton = (JButton) toolbar.getComponent(1);

        Assertions.assertTrue(groupButton.getToolTipText().startsWith("Group selection"));
        Assertions.assertTrue(scenarioButton.getToolTipText().startsWith("Combine selection as a scenario"));
    }

}
