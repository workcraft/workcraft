package org.workcraft.gui.panels;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.workcraft.Framework;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ContainerAdapter;
import java.awt.event.ContainerEvent;
import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.List;

class TaskManagerPanelTests {

    private final List<Boolean> addedOnEdt = new ArrayList<>();
    private TaskManagerPanel panel;

    @BeforeEach
    void createPanel() {
        panel = new TaskManagerPanel(() -> { });
        JScrollPane scroll = (JScrollPane) panel.getComponent(0);
        Container content = (Container) scroll.getViewport().getView();
        content.addContainerListener(new ContainerAdapter() {
            @Override
            public void componentAdded(ContainerEvent e) {
                addedOnEdt.add(SwingUtilities.isEventDispatchThread());
            }
        });
    }

    @AfterEach
    void removePanel() {
        Framework.getInstance().getTaskManager().removeObserver(panel);
    }

    @Test
    void testTaskStartingOnOtherThreadAddsControlOnEdt() {
        Assertions.assertFalse(panel.taskStarting("Task").isCancelRequested());
        Assertions.assertEquals(List.of(true), addedOnEdt);
    }

    @Test
    void testTaskStartingOnEdtAddsControl() throws InterruptedException, InvocationTargetException {
        SwingUtilities.invokeAndWait(() -> panel.taskStarting("Task"));
        Assertions.assertEquals(List.of(true), addedOnEdt);
    }

}
