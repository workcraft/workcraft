package org.workcraft.workspace;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.workcraft.gui.workspace.Path;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

class WorkspaceConcurrencyTests {

    private static final int ROUNDS = 20000;
    private static final int THREADS = 8;
    private static final long TIMEOUT_SECONDS = 30;

    // Works are added and removed on one thread (as by tasks) while another reads them (as the GUI does)
    @Test
    void changesWhileReadingTest() throws InterruptedException {
        Workspace workspace = new Workspace();
        AtomicBoolean done = new AtomicBoolean();
        ConcurrentLinkedQueue<Throwable> failures = new ConcurrentLinkedQueue<>();

        Thread writer = new Thread(() -> {
            try {
                for (int i = 0; i < ROUNDS; i++) {
                    File file = new File("concurrency-" + (i % 10) + ".work");
                    Path<String> path = workspace.mountWorkFile(file);
                    WorkspaceEntry we = new WorkspaceEntry();
                    workspace.addWork(path, we);
                    workspace.removeWork(we);
                }
            } catch (Throwable e) {
                failures.add(e);
            } finally {
                done.set(true);
            }
        });

        Thread reader = new Thread(() -> {
            try {
                File file = new File("concurrency-0.work");
                while (!done.get()) {
                    for (WorkspaceEntry we : workspace.getWorks()) {
                        workspace.getFile(we);
                    }
                    workspace.getPath(file);
                    workspace.getWork(file);
                    workspace.getPermanentMountPaths();
                }
            } catch (Throwable e) {
                failures.add(e);
            }
        });

        writer.start();
        reader.start();
        writer.join(TimeUnit.SECONDS.toMillis(TIMEOUT_SECONDS));
        reader.join(TimeUnit.SECONDS.toMillis(TIMEOUT_SECONDS));
        Assertions.assertFalse(writer.isAlive() || reader.isAlive());
        Assertions.assertEquals(List.of(), new ArrayList<>(failures));
        Assertions.assertTrue(workspace.getWorks().isEmpty());
    }

    // Files of the same name mounted at once each get a path of their own
    @Test
    void distinctPathsTest() throws InterruptedException {
        Workspace workspace = new Workspace();
        CountDownLatch start = new CountDownLatch(1);
        ConcurrentLinkedQueue<Path<String>> paths = new ConcurrentLinkedQueue<>();
        List<Thread> threads = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            File file = new File("dir" + i, "same-name.work");
            Thread thread = new Thread(() -> {
                try {
                    start.await();
                    paths.add(workspace.mountWorkFile(file));
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });

            threads.add(thread);
            thread.start();
        }
        start.countDown();
        for (Thread thread : threads) {
            thread.join(TimeUnit.SECONDS.toMillis(TIMEOUT_SECONDS));
        }
        Set<Path<String>> distinctPaths = new HashSet<>(paths);
        Assertions.assertEquals(THREADS, paths.size());
        Assertions.assertEquals(THREADS, distinctPaths.size());
    }

}
