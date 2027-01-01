package org.workcraft.tasks;

import org.workcraft.gui.tasks.TaskControl;
import org.workcraft.utils.GuiUtils;

import javax.swing.*;
import java.awt.*;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

final class OperationCancelDialog<T> extends JDialog implements ProgressMonitor<T> {

    private static final long serialVersionUID = 4633136071864781499L;
    private static final int SHOW_DELAY_MS = 1000;
    // Beyond any screen
    private static final Point HIDDEN_LOCATION = new Point(-20000, -20000);
    private final TaskControl taskControl;
    private Result<? extends T> result = null;

    OperationCancelDialog(Window owner, String description) {
        setModal(true);
        taskControl = new TaskControl(description);
        Container content = this.getContentPane();
        content.setLayout(new BorderLayout(2, 2));
        content.add(taskControl, BorderLayout.CENTER);
        pack();
        setLocationRelativeTo(owner);
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent evt) {
                taskControl.cancel();
            }
        });

        getRootPane().registerKeyboardAction(event -> taskControl.cancel(),
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0),
                JComponent.WHEN_IN_FOCUSED_WINDOW);

        doLayout();
    }


    /**
     * Blocks the input at once, as a modal dialog, but only comes into view if the task is still running after a
     * delay, so that it does not flash for quick tasks. Returns when the task is finished.
     */
    void showWhileRunning() {
        Point location = getLocation();
        setLocation(HIDDEN_LOCATION);
        // A key pressed before the dialog is seen is not meant for it
        taskControl.setCancelEnabled(false);
        Timer timer = new Timer(SHOW_DELAY_MS, event -> {
            setLocation(location);
            taskControl.setCancelEnabled(true);
        });
        timer.setRepeats(false);
        timer.start();
        setVisible(true);
        timer.stop();
    }

    @Override
    public void setDetails(String details) {
        GuiUtils.runOnEdtLater(() -> taskControl.setDetails(details));
    }

    @Override
    public void progressUpdate(double completion) {
        GuiUtils.runOnEdtLater(() -> taskControl.setProgress(completion));
    }

    @Override
    public void stdout(byte[] data) {
    }

    @Override
    public void stderr(byte[] data) {
    }

    @Override
    public boolean isCancelRequested() {
        return taskControl.isCancelRequested();
    }

    @Override
    public void isFinished(Result<? extends T> result) {
        this.result = result;
        SwingUtilities.invokeLater(() -> setVisible(false));
    }

    // Set by the time the dialog closes, as only isFinished hides it
    Result<? extends T> getResult() {
        return result;
    }

}
