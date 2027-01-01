package org.workcraft.plugins;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.workcraft.Framework;
import org.workcraft.exceptions.DeserialisationException;
import org.workcraft.exceptions.OperationCancelledException;
import org.workcraft.plugins.CompatibilityManager.Answer;
import org.workcraft.utils.CommandUtils;
import org.workcraft.utils.WorkUtils;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

class CompatibilityManagerTests {

    private final CompatibilityManager manager = Framework.getInstance().getCompatibilityManager();
    private final AtomicInteger questionCount = new AtomicInteger();

    @TempDir
    private File dir;

    private File file;

    @BeforeAll
    static void init() {
        Framework.getInstance().init();
    }

    @BeforeEach
    void createFileOfNewerVersion() throws IOException {
        file = new File(dir, "newer.work");
        writeMeta("<compatibility major=\"999\" minor=\"0\" revision=\"0\" status=\"\"/>");
    }

    private void writeMeta(String meta) throws IOException {
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(file.toPath()))) {
            zip.putNextEntry(new ZipEntry("meta"));
            zip.write(meta.getBytes(StandardCharsets.UTF_8));
        }
    }

    @AfterEach
    void restoreDialog() {
        manager.setConfirmation(null);
    }

    private void answer(Answer value) {
        manager.setConfirmation((message, question) -> {
            questionCount.incrementAndGet();
            return value;
        });
    }

    private void read() throws IOException, DeserialisationException, OperationCancelledException {
        try (InputStream is = manager.process(file)) {
            Assertions.assertNotNull(is);
        }
    }

    @Test
    void fileOfNewerVersionIsReadWithoutUser()
            throws IOException, DeserialisationException, OperationCancelledException {

        read();
    }

    @Test
    void fileOfOlderVersionIsNotAskedAbout()
            throws IOException, DeserialisationException, OperationCancelledException {

        writeMeta("<compatibility major=\"1\" minor=\"0\" revision=\"0\" status=\"\"/>");
        answer(Answer.NO);
        read();
        Assertions.assertEquals(0, questionCount.get());
    }

    @Test
    void fileWithoutVersionIsNotAskedAbout()
            throws IOException, DeserialisationException, OperationCancelledException {

        writeMeta("<workcraft-meta/>");
        answer(Answer.NO);
        read();
        Assertions.assertEquals(0, questionCount.get());
    }

    @Test
    void acceptedFileIsNotAskedAboutAgain()
            throws IOException, DeserialisationException, OperationCancelledException {

        answer(Answer.YES);
        read();
        read();
        Assertions.assertEquals(1, questionCount.get());
    }

    @Test
    void changedFileIsAskedAboutAgain()
            throws IOException, DeserialisationException, OperationCancelledException {

        answer(Answer.YES);
        read();
        Assertions.assertTrue(file.setLastModified(file.lastModified() - 10000));
        read();
        Assertions.assertEquals(2, questionCount.get());
    }

    @Test
    void yesToAllAcceptsLaterFilesWithoutAsking()
            throws IOException, DeserialisationException, OperationCancelledException {

        // A manager of its own, as the answer is remembered until the end of the session
        CompatibilityManager sessionManager = new CompatibilityManager();
        sessionManager.setConfirmation((message, question) -> {
            questionCount.incrementAndGet();
            return Answer.YES_TO_ALL;
        });
        File otherFile = new File(dir, "other.work");
        Files.copy(file.toPath(), otherFile.toPath());
        for (File newerFile : List.of(file, otherFile, file)) {
            try (InputStream is = sessionManager.process(newerFile)) {
                Assertions.assertNotNull(is);
            }
        }
        Assertions.assertEquals(1, questionCount.get());
    }

    @Test
    void yesKeepsYesToAllOfAnotherTask()
            throws IOException, DeserialisationException, OperationCancelledException {

        CompatibilityManager sessionManager = new CompatibilityManager();
        List<File> files = List.of(file, new File(dir, "other.work"), new File(dir, "last.work"));
        for (File copy : files.subList(1, 3)) {
            Files.copy(file.toPath(), copy.toPath());
        }
        // The question about the second file is answered while the one about the first is shown
        sessionManager.setConfirmation((message, question) -> {
            if (questionCount.incrementAndGet() > 1) {
                return Answer.YES_TO_ALL;
            }
            Assertions.assertDoesNotThrow(() -> sessionManager.process(files.get(1)).close());
            return Answer.YES;
        });
        sessionManager.process(files.get(0)).close();
        sessionManager.process(files.get(2)).close();
        Assertions.assertEquals(2, questionCount.get());
    }

    @Test
    void declinedFileIsAskedAboutAgain() {
        answer(Answer.NO);
        Assertions.assertThrows(OperationCancelledException.class, this::read);
        Assertions.assertThrows(OperationCancelledException.class, this::read);
        Assertions.assertEquals(2, questionCount.get());
    }

    @Test
    void declinedFileIsNotLoaded() throws DeserialisationException {
        answer(Answer.NO);
        Assertions.assertNull(WorkUtils.loadModel(file));
    }

    @Test
    void declinedFileCancelsTask() throws DeserialisationException {
        answer(Answer.NO);
        AtomicBoolean isContinued = new AtomicBoolean();
        Assertions.assertNull(CommandUtils.computeCancellableOrNull("Test", monitor -> {
            try {
                Framework.getInstance().loadDetachedWork(file);
            } catch (DeserialisationException e) {
                throw new AssertionError(e);
            }
            isContinued.set(true);
            return "done";
        }));
        Assertions.assertFalse(isContinued.get());
        // The thread is not in a task anymore
        Assertions.assertNull(WorkUtils.loadModel(file));
    }

}
