package org.workcraft.tasks;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Stand-in for an external tool, run in its own JVM: "exit &lt;code&gt;" prints "output" and exits with the code,
 * "sleep" prints its process id on a line and runs until killed, "spawn" does the same after starting a "sleep"
 * child that shares its output.
 */
public final class ToolStub {

    private static final long SLEEP_MS = 60_000;

    private ToolStub() {
    }

    public static void main(String[] args) throws InterruptedException, IOException {
        if ("exit".equals(args[0])) {
            System.out.print("output");
            System.exit(Integer.parseInt(args[1]));
        }
        if ("spawn".equals(args[0])) {
            new ProcessBuilder(getCommand("sleep")).inheritIO().start();
        }
        System.out.println(ProcessHandle.current().pid());
        Thread.sleep(SLEEP_MS);
    }

    public static List<String> getCommand(String... args) {
        List<String> result = new ArrayList<>();
        result.add(new File(System.getProperty("java.home"), "bin/java").getPath());
        result.add("-cp");
        result.add(System.getProperty("java.class.path"));
        result.add(ToolStub.class.getName());
        result.addAll(List.of(args));
        return result;
    }

}
