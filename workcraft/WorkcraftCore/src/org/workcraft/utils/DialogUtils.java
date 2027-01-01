package org.workcraft.utils;

import org.workcraft.Framework;
import org.workcraft.exceptions.OperationCancelledException;
import org.workcraft.gui.MainWindow;
import org.workcraft.interop.Format;
import org.workcraft.interop.FormatFileFilter;
import org.workcraft.workspace.FileFilters;

import javax.swing.*;
import java.awt.*;
import java.awt.event.KeyEvent;
import java.io.File;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

public class DialogUtils {

    private static final String MESSAGE_TITLE = "Message";
    private static final String INFO_TITLE = "Information";
    public static final String ERROR_TITLE = "Error";
    private static final String WARNING_TITLE = "Warning";
    private static final String INPUT_TITLE = "Input";

    private static final String CONFIG_FILE_CHOOSER_WIDTH = "filechooser.width";
    private static final String CONFIG_FILE_CHOOSER_HEIGHT = "filechooser.height";
    private static final String YES_BUTTON_LABEL = "Yes";
    private static final String NO_BUTTON_LABEL = "No";
    private static final String YES_TO_ALL_BUTTON_LABEL = "Yes to all";
    private static final String CANCEL_BUTTON_LABEL = "Cancel";

    private static final AtomicInteger SILENT_COUNT = new AtomicInteger();

    /**
     * Run the action without showing message and confirmation dialogs, as in the mode without GUI: the messages are
     * only logged, and the questions are answered with their default choices. The mode is global rather than
     * per-thread, as dialogs of a command are usually raised by the threads of its tasks.
     */
    public static void runSilently(Runnable action) {
        callSilently(() -> {
            action.run();
            return null;
        });
    }

    public static <T> T callSilently(Supplier<T> action) {
        SILENT_COUNT.incrementAndGet();
        try {
            return action.get();
        } finally {
            SILENT_COUNT.decrementAndGet();
        }
    }

    public static boolean isSilent() {
        return SILENT_COUNT.get() > 0;
    }

    private static boolean isInteractive(Framework framework) {
        return framework.isInGuiMode() && !isSilent();
    }

    private static void logMessage(String message, int messageType) {
        if ((message != null) && !message.isEmpty()) {
            switch (messageType) {
                case JOptionPane.INFORMATION_MESSAGE -> LogUtils.logInfo(message);
                case JOptionPane.WARNING_MESSAGE -> LogUtils.logWarning(message);
                case JOptionPane.ERROR_MESSAGE -> LogUtils.logError(message);
                default -> LogUtils.logMessage(message);
            }
        }
    }

    public static void showMessage(String message, String title, int messageType, boolean log) {
        if (log) {
            logMessage(message, messageType);
        }
        Framework framework = Framework.getInstance();
        if (isInteractive(framework)) {
            MainWindow mainWindow = framework.getMainWindow();
            String text = TextUtils.truncateLines(message);
            JOptionPane.showMessageDialog(mainWindow, text, title, messageType);
        }
    }

    public static void showMessage(String message) {
        showMessage(message, MESSAGE_TITLE);
    }

    public static void showMessage(String message, String title) {
        showMessage(message, title, JOptionPane.PLAIN_MESSAGE, true);
    }

    public static void showInfo(String message) {
        showInfo(message, INFO_TITLE);
    }

    public static void showInfo(String message, String title) {
        showMessage(message, title, JOptionPane.INFORMATION_MESSAGE, true);
    }

    public static void showWarning(String message) {
        showWarning(message, WARNING_TITLE);
    }

    public static void showWarning(String message, String title) {
        showMessage(message, title, JOptionPane.WARNING_MESSAGE, true);
    }

    public static void showError(String message) {
        showError(message, ERROR_TITLE);
    }

    public static void showError(String message, String title) {
        showMessage(message, title, JOptionPane.ERROR_MESSAGE, true);
    }

    public static boolean showConfirm(String message, String question, String title, boolean defaultChoice) {
        return showConfirm(message, question, title, defaultChoice, JOptionPane.QUESTION_MESSAGE, true);
    }

    public static boolean showConfirmInfo(String message, String question) {
        return showConfirmInfo(message, question, INFO_TITLE, true);
    }

    public static boolean showConfirmInfo(String message, String question, String title, boolean defaultChoice) {
        return showConfirm(message, question, title, defaultChoice, JOptionPane.INFORMATION_MESSAGE, true);
    }

    public static boolean showConfirmWarning(String message, String question) {
        return showConfirmWarning(message, question, WARNING_TITLE, true);
    }

    public static boolean showConfirmWarning(String message, String question, String title, boolean defaultChoice) {
        return showConfirm(message, question, title, defaultChoice, JOptionPane.WARNING_MESSAGE, true);
    }

    public static boolean showConfirmError(String message, String question) {
        return showConfirmError(message, question, ERROR_TITLE,  true);
    }

    public static boolean showConfirmError(String message, String question, String title, boolean defaultChoice) {
        return showConfirm(message, question, title, defaultChoice, JOptionPane.ERROR_MESSAGE, true);
    }

    public static boolean showConfirm(String message, String question, String title, boolean defaultChoice,
            int messageType, boolean log) {

        boolean result = defaultChoice;
        if (log) {
            logMessage(message, messageType);
        }
        Framework framework = Framework.getInstance();
        if (isInteractive(framework)) {
            JButton yesButton = new JButton();
            JButton noButton = new JButton();
            JButton[] options = {yesButton, noButton};
            JOptionPane pane = new JOptionPane(TextUtils.truncateLines(message) + question,
                    messageType, JOptionPane.YES_NO_OPTION, null, options, defaultChoice ? yesButton : noButton);

            JDialog dialog = pane.createDialog(framework.getMainWindow(), title);
            dialog.setDefaultCloseOperation(JFrame.HIDE_ON_CLOSE);
            setupDialogPaneButton(dialog, pane, yesButton, YES_BUTTON_LABEL);
            setupDialogPaneButton(dialog, pane, noButton, NO_BUTTON_LABEL);

            dialog.pack();
            dialog.setVisible(true);
            dialog.dispose();
            result = pane.getValue() == yesButton;
        }
        return result;
    }

    public static int showYesNoCancel(String message, String title) {
        return showYesNoCancel(message, title, JOptionPane.YES_OPTION, JOptionPane.QUESTION_MESSAGE);
    }

    public static int showYesNoCancelWarning(String message, String title) {
        return showYesNoCancel(message, title, JOptionPane.YES_OPTION, JOptionPane.WARNING_MESSAGE);
    }

    public static int showYesNoCancel(String message, String title, int defaultChoice, int messageType) {
        // The option constants of JOptionPane are the positions of these buttons
        return showChoice(message, title, defaultChoice, messageType,
                YES_BUTTON_LABEL, NO_BUTTON_LABEL, CANCEL_BUTTON_LABEL);
    }

    /**
     * Asks a question that can also be answered for all further cases at once.
     *
     * @return 0 for "Yes" (also if there is no GUI), 1 for "Yes to all", 2 for "No" (also if the dialog is closed)
     */
    public static int showYesAllNoWarning(String message, String title) {
        return showChoiceDialog(message, title, 0, JOptionPane.WARNING_MESSAGE, 0,
                YES_BUTTON_LABEL, YES_TO_ALL_BUTTON_LABEL, NO_BUTTON_LABEL);
    }

    /**
     * Asks to choose one of the buttons, whose labels must start with different letters (used as shortcut keys).
     *
     * @return index of the chosen button; the last one if the dialog is closed or there is no GUI
     */
    public static int showChoice(String message, String title, int defaultChoice, int messageType, String... labels) {
        return showChoiceDialog(message, title, defaultChoice, messageType, labels.length - 1, labels);
    }

    private static int showChoiceDialog(String message, String title, int defaultChoice, int messageType,
            int nonInteractiveChoice, String... labels) {

        int result = nonInteractiveChoice;
        Framework framework = Framework.getInstance();
        if (isInteractive(framework)) {
            JButton[] buttons = new JButton[labels.length];
            Arrays.setAll(buttons, i -> new JButton());
            JOptionPane pane = new JOptionPane(message, messageType, JOptionPane.DEFAULT_OPTION,
                    null, buttons, buttons[defaultChoice]);

            JDialog dialog = pane.createDialog(framework.getMainWindow(), title);
            dialog.setDefaultCloseOperation(JFrame.HIDE_ON_CLOSE);
            for (int i = 0; i < labels.length; i++) {
                setupDialogPaneButton(dialog, pane, buttons[i], labels[i]);
            }
            dialog.pack();
            dialog.setVisible(true);
            dialog.dispose();
            int index = Arrays.asList(buttons).indexOf(pane.getValue());
            result = (index >= 0) ? index : labels.length - 1;
        }
        return result;
    }

    public static boolean showOkCancel(String message, String title) {
        return showOkCancel(message, title, true, JOptionPane.PLAIN_MESSAGE);
    }


    public static boolean showOkCancelWarning(String message, String title) {
        return showOkCancel(message, title, true, JOptionPane.WARNING_MESSAGE);
    }

    private static boolean showOkCancel(String message, String title, boolean defaultChoice, int messageType) {
        Framework framework = Framework.getInstance();
        if (isInteractive(framework)) {
            MainWindow mainWindow = framework.getMainWindow();
            int result = JOptionPane.showConfirmDialog(mainWindow, message, title, JOptionPane.OK_CANCEL_OPTION, messageType);
            return result == JOptionPane.OK_OPTION;
        }
        return defaultChoice;
    }

    private static void setupDialogPaneButton(JDialog dialog, JOptionPane pane, JButton button, String label) {
        button.setText(label);
        // The first letter of "Yes to all" is taken by "Yes"
        char mnemonic = YES_TO_ALL_BUTTON_LABEL.equals(label) ? 'A' : label.charAt(0);
        button.setMnemonic(mnemonic);
        int key = KeyEvent.getExtendedKeyCodeForChar(mnemonic);
        button.addActionListener(l -> buttonAction(dialog, pane, button));
        dialog.getRootPane().registerKeyboardAction(event -> buttonAction(dialog, pane, button),
                KeyStroke.getKeyStroke(key, 0),
                JComponent.WHEN_IN_FOCUSED_WINDOW);
    }

    private static void buttonAction(JDialog dialog, JOptionPane pane, JButton button) {
        pane.setValue(button);
        dialog.setVisible(false);
    }

    public static String showInput(String message, String initial) {
        return showInput(message, INPUT_TITLE, initial);
    }

    public static String showInput(String message, String title, String initial) {
        Framework framework = Framework.getInstance();
        if (framework.isInGuiMode()) {
            MainWindow mainWindow = framework.getMainWindow();
            return (String) JOptionPane.showInputDialog(mainWindow, message, title,
                    JOptionPane.QUESTION_MESSAGE, null, null, initial);
        }
        return initial;
    }

    public static JFileChooser createFileOpener(String title, boolean allowWorkFiles, Format format) {
        JFileChooser fc = new JFileChooser();
        fc.setDialogType(JFileChooser.OPEN_DIALOG);
        fc.setDialogTitle(title);
        boolean allowAllFileFilter = true;
        if (allowWorkFiles) {
            fc.setFileFilter(FileFilters.DOCUMENT_FILES);
            allowAllFileFilter = false;
        }
        if (format != null) {
            fc.addChoosableFileFilter(new FormatFileFilter(format));
            allowAllFileFilter = false;
        }
        fc.setCurrentDirectory(Framework.getInstance().getLastDirectory());
        fc.setAcceptAllFileFilterUsed(allowAllFileFilter);
        return fc;
    }

    public static JFileChooser createFileSaver(String title, File file, Format format) {
        JFileChooser fc = new JFileChooser();
        fc.setDialogType(JFileChooser.SAVE_DIALOG);
        fc.setDialogTitle(title);
        // Set file name
        fc.setSelectedFile(file);
        // Set working directory
        if (file.exists()) {
            fc.setCurrentDirectory(file.getParentFile());
        } else {
            fc.setCurrentDirectory(Framework.getInstance().getLastDirectory());
        }
        // Set file filters
        fc.setAcceptAllFileFilterUsed(false);
        if (format == null) {
            fc.setFileFilter(FileFilters.DOCUMENT_FILES);
        } else {
            fc.setFileFilter(new FormatFileFilter(format));
        }
        return fc;
    }

    public static File chooseValidSaveFileOrCancel(JFileChooser fc, Format format) throws OperationCancelledException {
        while (DialogUtils.showFileSaver(fc)) {
            String path = fc.getSelectedFile().getPath();
            if (format == null) {
                if (!FileFilters.isWorkPath(path)) {
                    path += FileFilters.DOCUMENT_EXTENSION;
                }
            } else {
                String extension = format.getExtension();
                if (!path.endsWith(extension)) {
                    path += extension;
                }
            }

            File file = new File(path);
            File directory = FileUtils.getNonWritableDirectoryOrNull(file);
            if (directory != null) {
                showError("Cannot create files in directory '" + directory.getName() + "'.\n"
                        + "Choose a different directory.", "Save work");

                continue;
            }
            if (!file.exists()) {
                return file;
            }
            if (FileUtils.isNonWritableFile(file)) {
                showError("The file '" + file.getName() + "' cannot be written.\nChoose a different file.", "Save work");
                continue;
            }

            String message = "The file '" + file.getName() + "' already exists";
            String question = ".\nOverwrite it?";
            if (DialogUtils.showConfirmWarning(message, question, "Save work", false)) {
                return file;
            }
        }
        throw new OperationCancelledException();
    }

    public static boolean showFileOpener(JFileChooser fc) {
        Framework framework = Framework.getInstance();
        if (framework.isInGuiMode()) {
            MainWindow mainWindow = framework.getMainWindow();
            loadFileChooserSize(fc);
            int returnValue = fc.showOpenDialog(mainWindow);
            saveFileChooserSize(fc);
            return returnValue == JFileChooser.APPROVE_OPTION;
        }
        return false;
    }

    public static boolean showFileSaver(JFileChooser fc) {
        Framework framework = Framework.getInstance();
        if (framework.isInGuiMode()) {
            loadFileChooserSize(fc);
            MainWindow mainWindow = framework.getMainWindow();
            int returnValue = fc.showSaveDialog(mainWindow);
            saveFileChooserSize(fc);
            return returnValue == JFileChooser.APPROVE_OPTION;
        }
        return false;
    }

    private static void loadFileChooserSize(JFileChooser fc) {
        Framework framework = Framework.getInstance();

        String widthStr = framework.getConfigVar(CONFIG_FILE_CHOOSER_WIDTH, false);
        int width = ParseUtils.parseInt(widthStr, -1);

        String heightStr = framework.getConfigVar(CONFIG_FILE_CHOOSER_HEIGHT, false);
        int height = ParseUtils.parseInt(heightStr, -1);

        if ((width > 0) && (height > 0)) {
            Dimension size = new Dimension(width, height);
            fc.setPreferredSize(size);
        }
    }

    private static void saveFileChooserSize(JFileChooser fc) {
        Framework framework = Framework.getInstance();
        framework.setConfigVar(CONFIG_FILE_CHOOSER_WIDTH, Integer.toString(fc.getWidth()), false);
        framework.setConfigVar(CONFIG_FILE_CHOOSER_HEIGHT, Integer.toString(fc.getHeight()), false);
    }

}
