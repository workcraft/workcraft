package org.workcraft.tasks;

import org.workcraft.interop.ExternalProcess;
import org.workcraft.interop.ExternalProcessListener;
import org.workcraft.shared.DataAccumulator;
import org.workcraft.utils.LogUtils;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public class ExternalProcessTask implements Task<ExternalProcessOutput>, ExternalProcessListener {

    private static final long KILL_TIMEOUT_MS = 2000;
    private static final long CANCEL_POLL_MS = 20;

    // Exit does not stop child processes, so tools still running then would outlive Workcraft
    private static final Set<ExternalProcess> RUNNING_PROCESSES = ConcurrentHashMap.newKeySet();

    static {
        try {
            Runtime.getRuntime().addShutdownHook(new Thread(ExternalProcessTask::killRunningProcesses));
        } catch (IllegalStateException ignored) {
            // Loaded during shutdown: nothing can be registered any more
        }
    }

    private final List<String> args;
    private final File directory;
    private final boolean printStdout;
    private final boolean printStderr;

    private final CountDownLatch finished = new CountDownLatch(1);
    private int returnCode;
    private boolean userCancelled = false;
    private ProgressMonitor<? super ExternalProcessOutput> monitor;

    private final DataAccumulator stdoutAccum = new DataAccumulator();
    private final DataAccumulator stderrAccum = new DataAccumulator();

    public ExternalProcessTask(List<String> args, File directory) {
        this(args, directory, false, false);
    }

    public ExternalProcessTask(List<String> args, File directory, boolean printStdout, boolean printStderr) {
        this.args = args;
        this.directory = directory;
        this.printStdout = printStdout;
        this.printStderr = printStderr;
    }

    @Override
    public Result<? extends ExternalProcessOutput> run(ProgressMonitor<? super ExternalProcessOutput> monitor) {
        this.monitor = monitor;

        ExternalProcess process = new ExternalProcess(args.toArray(new String[0]), directory);

        process.addListener(this);

        try {
            ExternalProcess.printCommandLine(this.args);
            process.start();
        } catch (IOException e) {
            LogUtils.logError(e.getMessage());
            return Result.exception(e);
        }
        RUNNING_PROCESSES.add(process);

        while (true) {
            if (monitor.isCancelRequested() && process.isRunning()) {
                process.cancel();
                userCancelled = true;
            }
            try {
                if (finished.await(CANCEL_POLL_MS, TimeUnit.MILLISECONDS)) {
                    break;
                }
            } catch (InterruptedException e) {
                process.cancel();
                userCancelled = true;
                break;
            }
        }
        RUNNING_PROCESSES.remove(process);

        if (userCancelled) {
            return Result.cancel();
        }

        ExternalProcessOutput output = new ExternalProcessOutput(
                returnCode, stdoutAccum.getData(), stderrAccum.getData());

        return Result.success(output);
    }

    /**
     * Kill the tools of all running tasks with the processes they started, and wait for them to exit,
     * so that their temporary files can be deleted.
     */
    public static void killRunningProcesses() {
        long deadline = System.currentTimeMillis() + KILL_TIMEOUT_MS;
        try {
            for (ExternalProcess process : RUNNING_PROCESSES) {
                process.cancelAndWait(deadline);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public void outputData(byte[] data) {
        try {
            stdoutAccum.write(data);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        monitor.stdout(data);
        if (printStdout) {
            String text = new String(data, StandardCharsets.UTF_8);
            LogUtils.logStdout(text);
        }
    }

    @Override
    public void errorData(byte[] data) {
        try {
            stderrAccum.write(data);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        monitor.stderr(data);
        if (printStderr) {
            String text = new String(data, StandardCharsets.UTF_8);
            LogUtils.logStderr(text);
        }
    }

    @Override
    public void processFinished(int returnCode) {
        try {
            stdoutAccum.flush();
            stderrAccum.flush();
        } catch (IOException ignored) {
        }
        this.returnCode = returnCode;
        finished.countDown();
    }

}
