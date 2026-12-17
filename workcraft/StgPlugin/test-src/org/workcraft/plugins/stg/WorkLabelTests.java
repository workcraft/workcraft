package org.workcraft.plugins.stg;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.workcraft.Framework;
import org.workcraft.exceptions.DeserialisationException;
import org.workcraft.utils.PackageUtils;
import org.workcraft.utils.WorkspaceUtils;
import org.workcraft.workspace.ModelEntry;
import org.workcraft.workspace.WorkspaceEntry;

import java.io.File;
import java.io.IOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

class WorkLabelTests {

    // A file name that no other test uses, so works of other tests cannot clash with it
    private static final String FILE_NAME = "work-label.stg.work";
    private static final String NAME = "work-label.stg";

    @TempDir
    private Path dir;

    private final List<WorkspaceEntry> wes = new ArrayList<>();

    @BeforeAll
    static void init() {
        Framework.getInstance().init();
    }

    @AfterEach
    void closeWorks() {
        wes.forEach(Framework.getInstance()::closeWork);
    }

    private WorkspaceEntry load(String dirPath) throws IOException, URISyntaxException, DeserialisationException {
        String workPath = PackageUtils.getPackagePath(getClass(), "celement.stg.work");
        URL url = ClassLoader.getSystemClassLoader().getResource(workPath);
        Path fileDir = Files.createDirectories(dir.resolve(dirPath));
        File file = Files.copy(Path.of(url.toURI()), fileDir.resolve(FILE_NAME)).toFile();
        WorkspaceEntry we = Framework.getInstance().loadWork(file, false);
        wes.add(we);
        return we;
    }

    @Test
    void uniqueNameTest() throws IOException, URISyntaxException, DeserialisationException {
        WorkspaceEntry we = load("a/lib1");
        Assertions.assertEquals(NAME, WorkspaceUtils.getLabelName(we));
        Assertions.assertNull(WorkspaceUtils.getLabelQualifier(we));
    }

    @Test
    void nearestDirectoryTest() throws IOException, URISyntaxException, DeserialisationException {
        WorkspaceEntry we1 = load("a/lib1");
        WorkspaceEntry we2 = load("a/lib2");
        Assertions.assertEquals(NAME, WorkspaceUtils.getLabelName(we1));
        Assertions.assertEquals("lib1", WorkspaceUtils.getLabelQualifier(we1));
        Assertions.assertEquals("lib2", WorkspaceUtils.getLabelQualifier(we2));
    }

    @Test
    void fartherDirectoryTest() throws IOException, URISyntaxException, DeserialisationException {
        WorkspaceEntry we1 = load("a/lib");
        WorkspaceEntry we2 = load("b/lib");
        Assertions.assertEquals("a/...", WorkspaceUtils.getLabelQualifier(we1));
        Assertions.assertEquals("b/...", WorkspaceUtils.getLabelQualifier(we2));
    }

    @Test
    void ambiguousElisionTest() throws IOException, URISyntaxException, DeserialisationException {
        // "p/..." would fit both p/q and p/r, so the full tail is shown for p/q
        WorkspaceEntry we1 = load("p/q/s");
        WorkspaceEntry we2 = load("p/r/s");
        WorkspaceEntry we3 = load("x/q/s");
        Assertions.assertEquals("p/q/s", WorkspaceUtils.getLabelQualifier(we1));
        Assertions.assertEquals("r/...", WorkspaceUtils.getLabelQualifier(we2));
        Assertions.assertEquals("x/...", WorkspaceUtils.getLabelQualifier(we3));
    }

    @Test
    void nestedDirectoryTest() throws IOException, URISyntaxException, DeserialisationException {
        // One directory path is the tail of the other
        WorkspaceEntry we1 = load("lib");
        WorkspaceEntry we2 = load("x/lib");
        Assertions.assertEquals("x/...", WorkspaceUtils.getLabelQualifier(we2));
        Assertions.assertNotNull(WorkspaceUtils.getLabelQualifier(we1));
        Assertions.assertNotEquals(WorkspaceUtils.getLabelQualifier(we1), WorkspaceUtils.getLabelQualifier(we2));
    }

    @Test
    void clashGoneAfterCloseTest() throws IOException, URISyntaxException, DeserialisationException {
        WorkspaceEntry we1 = load("a/lib1");
        WorkspaceEntry we2 = load("a/lib2");
        Framework.getInstance().closeWork(we2);
        wes.remove(we2);
        Assertions.assertNull(WorkspaceUtils.getLabelQualifier(we1));
    }

    @Test
    void directoryTest() {
        // Linked directories of the same name are told apart as works are
        File dir1 = dir.resolve("a/x/lib").toFile();
        File dir2 = dir.resolve("b/x/lib").toFile();
        File dir3 = dir.resolve("c/other").toFile();
        List<File> dirs = List.of(dir1, dir2, dir3);
        Assertions.assertEquals("a/...", WorkspaceUtils.getLabelQualifier(dir1, dirs));
        Assertions.assertEquals("b/...", WorkspaceUtils.getLabelQualifier(dir2, dirs));
        Assertions.assertNull(WorkspaceUtils.getLabelQualifier(dir3, dirs));
    }

    @Test
    void unsavedWorkTest() {
        WorkspaceEntry we = Framework.getInstance().createWork(new ModelEntry(new StgDescriptor(), new Stg()),
                "unsaved-label");

        wes.add(we);
        Assertions.assertEquals(we.getTitle(), WorkspaceUtils.getLabelName(we));
        Assertions.assertNull(WorkspaceUtils.getLabelQualifier(we));
    }

    @Test
    void savedFileTest() throws IOException, URISyntaxException, DeserialisationException {
        WorkspaceEntry savedWe = load("a");
        Assertions.assertEquals(dir.resolve("a").resolve(FILE_NAME).toFile(),
                WorkspaceUtils.getSavedFileOrNull(savedWe));

        WorkspaceEntry unsavedWe = Framework.getInstance().createWork(new ModelEntry(new StgDescriptor(), new Stg()),
                "unsaved-file");

        wes.add(unsavedWe);
        Assertions.assertNotNull(Framework.getInstance().getWorkspace().getFile(unsavedWe));
        Assertions.assertNull(WorkspaceUtils.getSavedFileOrNull(unsavedWe));
    }

}
