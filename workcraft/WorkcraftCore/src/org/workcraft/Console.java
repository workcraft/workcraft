package org.workcraft;

import org.mozilla.javascript.Context;
import org.mozilla.javascript.RhinoException;
import org.mozilla.javascript.WrappedException;
import org.workcraft.exceptions.OperationCancelledException;
import org.workcraft.gui.MainWindow;
import org.workcraft.tasks.TaskManager;
import org.workcraft.utils.DesktopApi;
import org.workcraft.utils.FileUtils;
import org.workcraft.utils.JarUtils;
import org.workcraft.utils.LogUtils;
import org.workcraft.workspace.FileFilters;
import org.workcraft.workspace.WorkspaceEntry;

import javax.swing.*;
import java.io.*;
import java.lang.reflect.InvocationTargetException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;

public class Console {

    private static final long TASK_CANCEL_TIMEOUT_MS = 5000;

    static {
        // Enable font antialiasing
        System.setProperty("awt.useSystemAAFontSettings", "on");
        System.setProperty("swing.aatext", "true");

        //Allows menu bar of OS X to be used instead of being in the Workcraft main window.
        if (DesktopApi.getOs().isMac()) {
            System.setProperty("apple.laf.useScreenMenuBar", "true");
            System.setProperty("apple.eawt.quitStrategy", "CLOSE_ALL_WINDOWS");
        }
    }

    public static void main(String[] args) {
        LogUtils.logMessage(Info.getFullTitle() + '\n'
                + Info.getCopyright() + '\n'
                + Info.getJavaDescription() + '\n');

        Options options = new Options(args);
        List<String> unsupportedFlags = options.getUnsupportedFlags();
        if (!unsupportedFlags.isEmpty()) {
            LogUtils.logError("Unsupported command line options:\n  " + String.join("\n  ", unsupportedFlags));
            LogUtils.logMessage(Options.getHelpMessage());
            System.exit(1);
        }

        if (options.hasVersionFlag()) {
            LogUtils.logMessage(Info.getVersion().toString());
            System.exit(0);
        }

        if (options.hasHelpFlag()) {
            LogUtils.logMessage(Options.getHelpMessage());
            System.exit(0);
        }

        Integer port = options.getPort();
        if ((port != null) && reuseRunningInstance(port, options.getDirectory(), options.getPaths())) {
            LogUtils.logInfo("Reusing Workcraft instance on port " + port);
            System.exit(0);
        }

        Framework framework = Framework.getInstance();
        framework.setWorkingDirectory(options.getDirectory());

        // NOTE: Initialisation of plugins needs to be before config because of plugin-specific settings
        framework.init();

        // NOTE: Config needs to be loaded and applied before scripts
        File configFile = framework.getFileByAbsoluteOrRelativePath(options.getConfig());
        if (!options.hasNoConfigLoadFlag()) {
            framework.loadMainConfig(configFile);
        }
        List<File> configAdditionFiles = new ArrayList<>();
        for (String configAddition : options.getConfigAdditions()) {
            File configAdditionFile = framework.getFileByAbsoluteOrRelativePath(configAddition);
            if (configAdditionFile != null) {
                framework.loadAdditionalConfig(configAdditionFile);
                configAdditionFiles.add(configAdditionFile);
            }
        }
        framework.setConfigFiles(configFile, configAdditionFiles);
        framework.applyConfig();
        // Config needs to be saved on exit
        if (!options.hasNoConfigSaveFlag()) {
            Runtime.getRuntime().addShutdownHook(new Thread(() -> framework.saveConfig(configFile)));
        }

        // NOTE: Resource scripts should run after config (and possibly before GUI)
        execScriptResources();

        if (!options.hasNoGuiFlag()) {
            framework.startGUI();
            // In absence of JavaScript, treat additional command line parameters as work files to open
            if (options.getScript() == null) {
                openWorkFiles(options.getPaths());
            }
        }

        // In presence of JavaScript, pass additional command line parameters to the script
        if (options.getScript() != null) {
            execScriptParameter(options.getScript(), options.getPaths());
        }

        // Wait for external requests via socket port
        if (port != null) {
            new Thread(() -> processExternalRequests(port)).start();
        }

        // Process user input until shutdown
        while (true) {
            if (framework.isShutdownRequested()) {
                processShutdownRequest();
            } else if (framework.isInGuiMode()) {
                processGuiWait();
            } else {
                processNonguiInput();
            }
        }
    }

    private static boolean reuseRunningInstance(int port, File directory, Collection<String> paths) {
        try (Socket socket = new Socket(InetAddress.getByName(null), port)) {
            BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
            for (String path : paths) {
                File file = FileUtils.getFileByAbsoluteOrRelativePath(path, directory);
                writer.write(file.getAbsolutePath() + '\n');
                writer.flush();
            }
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    private static void processExternalRequests(int port) {
        try (ServerSocket serverSocket = new ServerSocket(port)) {
            while (true) {
                Socket socket = serverSocket.accept();
                BufferedReader reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                Collection<String> paths = reader.lines().collect(Collectors.toList());
                openWorkFiles(paths);
                socket.close();
            }
        } catch (IOException e) {
            LogUtils.logError("Cannot open Workcraft reuse service on port " + port + ": " + e.getMessage());
        }
    }

    private static void execScriptResources() {
        Framework framework = Framework.getInstance();
        try {
            for (String scriptName : JarUtils.getResourcePaths("scripts/")) {
                LogUtils.logMessage("  Executing script: " + scriptName);
                try {
                    framework.execJavaScriptResource(scriptName);
                } catch (IOException e) {
                    LogUtils.logError("Cannot execute script file '" + scriptName + "'");
                }
            }
        } catch (IOException e) {
            LogUtils.logError("Cannot read script resources: " + e.getMessage());
        }
    }

    private static void openWorkFiles(Collection<String> paths) {
        Framework framework = Framework.getInstance();
        MainWindow mainWindow = framework.getMainWindow();
        for (String path : paths) {
            if (!FileFilters.isWorkPath(path)) {
                LogUtils.logError("Skipping not a work file '" + path + "'");
            } else {
                File file = framework.getFileByAbsoluteOrRelativePath(path);
                if (!FileUtils.isReadableFile(file)) {
                    LogUtils.logError("Cannot read work file '" + path + "'");
                } else {
                    mainWindow.openWork(file);
                }
            }
        }
    }

    @SuppressWarnings("PMD.DoNotTerminateVM")
    private static void execScriptParameter(String script, Collection<String> paths) {
        if (script != null) {
            Framework framework = Framework.getInstance();
            framework.setArgs(paths);
            try {
                File scriptFile = framework.getFileByAbsoluteOrRelativePath(script);
                if ((scriptFile != null) && scriptFile.exists() && scriptFile.isFile() && scriptFile.canRead()) {
                    LogUtils.logMessage("Executing script file " + script + "...");
                    framework.execJavaScriptFile(scriptFile);
                } else {
                    LogUtils.logMessage("Executing raw script:\n" + script);
                    framework.execJavaScript(script);
                }
            } catch (WrappedException e) {
                e.getWrappedException().printStackTrace();
                System.exit(1);
            } catch (IOException | RhinoException e) {
                LogUtils.logError(e.getMessage());
                System.exit(1);
            }
        }
    }

    @SuppressWarnings("PMD.DoNotTerminateVM")
    private static void processShutdownRequest() {
        // GUI shutdown asks the user and cancels the tasks itself
        if (!Framework.getInstance().isInGuiMode()) {
            cancelRunningTasks();
        }
        try {
            SwingUtilities.invokeAndWait(() -> {
                try {
                    Framework.getInstance().shutdownGUI();
                    LogUtils.logMessage("Shutting down...");
                    System.exit(0);
                } catch (OperationCancelledException e) {
                    Framework.getInstance().abortShutdown();
                }
            });
        } catch (InterruptedException | InvocationTargetException e) {
            LogUtils.logError("Cannot exit Workcraft, see the 'Problems' tab for details");
            e.printStackTrace();
            // Otherwise the exit would be tried again at once, and fail in an endless loop
            Framework.getInstance().abortShutdown();
        }
    }

    private static void cancelRunningTasks() {
        TaskManager taskManager = Framework.getInstance().getTaskManager();
        Collection<WorkspaceEntry> busyWes = taskManager.getBusyWorks();
        if (busyWes.isEmpty()) {
            return;
        }
        LogUtils.logMessage("Cancelling running tasks...");
        busyWes.forEach(taskManager::cancelTasks);
        // Give the tasks time to stop their tools and register their temporary files for deletion on exit
        long deadline = System.currentTimeMillis() + TASK_CANCEL_TIMEOUT_MS;
        while (!taskManager.getBusyWorks().isEmpty() && (System.currentTimeMillis() < deadline)) {
            try {
                Thread.sleep(20);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
        if (!taskManager.getBusyWorks().isEmpty()) {
            LogUtils.logWarning("Exiting with tasks still running");
        }
    }

    private static void processGuiWait() {
        try {
            Thread.sleep(100);
        } catch (InterruptedException e) {
            System.err.println(e.getMessage());
        }
    }

    private static void processNonguiInput() {
        System.out.print("js>");
        BufferedReader reader = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        try {
            Framework framework = Framework.getInstance();
            String line = reader.readLine();
            if (line == null) {
                System.out.println();
                LogUtils.logError("No console input available");
                framework.shutdown();
            } else {
                Object result = framework.execJavaScript(line);
                Context.enter();
                String out = Context.toString(result);
                Context.exit();
                if (!"undefined".equals(out)) {
                    System.out.println(out);
                }
            }
        } catch (org.mozilla.javascript.WrappedException e) {
            Throwable we = e.getWrappedException();
            System.err.println(we.getClass().getName() + ' ' + we.getMessage());
        } catch (IOException | org.mozilla.javascript.RhinoException e) {
            System.err.println(e.getMessage());
        }
    }

}
