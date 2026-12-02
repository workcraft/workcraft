package org.workcraft.plugins.stg;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.workcraft.Framework;
import org.workcraft.exceptions.DeserialisationException;
import org.workcraft.exceptions.SerialisationException;
import org.workcraft.utils.PackageUtils;
import org.workcraft.utils.WorkspaceUtils;
import org.workcraft.workspace.Workspace;
import org.workcraft.workspace.WorkspaceEntry;

import java.io.File;
import java.io.IOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;

class DetachedWorkTests {

    private File file;

    @BeforeAll
    static void init() {
        Framework.getInstance().init();
    }

    @BeforeEach
    void copyFixture(@TempDir Path dir) throws IOException, URISyntaxException {
        // Fresh copy, so works loaded by other tests do not interfere
        String workPath = PackageUtils.getPackagePath(getClass(), "celement.stg.work");
        URL url = ClassLoader.getSystemClassLoader().getResource(workPath);
        Path src = Path.of(url.toURI());
        file = Files.copy(src, dir.resolve(src.getFileName())).toFile();
    }

    @Test
    void loadDetachedWorkTest() throws DeserialisationException {
        Framework framework = Framework.getInstance();
        Workspace workspace = framework.getWorkspace();
        WorkspaceEntry we = framework.loadDetachedWork(file);
        Assertions.assertNull(workspace.getWork(file));
        Assertions.assertNull(we.getWorkspacePath());
        Assertions.assertFalse(we.isChanged());
        Assertions.assertEquals("celement.stg", we.getTitle());
        Assertions.assertEquals(file, workspace.getFile(we));
    }

    @Test
    void unregisteredWorkFileTest() {
        // Not the workspace directory, which the empty path of an unregistered work used to give
        Assertions.assertNull(Framework.getInstance().getWorkspace().getFile(new WorkspaceEntry()));
    }

    @Test
    void saveDetachedWorkTest() throws DeserialisationException, SerialisationException, IOException {
        Framework framework = Framework.getInstance();
        WorkspaceEntry we = framework.loadDetachedWork(file);
        we.setChanged(true);
        Files.delete(file.toPath());
        framework.saveWork(we, file);
        Assertions.assertTrue(file.exists());
        Assertions.assertFalse(we.isChanged());
        Assertions.assertNull(framework.getWorkspace().getWork(file));
    }

    @Test
    void saveReadOnlyWorkTest() throws DeserialisationException, IOException {
        Framework framework = Framework.getInstance();
        WorkspaceEntry we = framework.loadDetachedWork(file);
        byte[] content = Files.readAllBytes(file.toPath());
        Assertions.assertTrue(file.setWritable(false));
        try {
            SerialisationException e = Assertions.assertThrows(SerialisationException.class,
                    () -> framework.saveWork(we, file));

            Assertions.assertEquals("Cannot write file '" + file.getPath() + "'", e.getMessage());
            Assertions.assertArrayEquals(content, Files.readAllBytes(file.toPath()));
        } finally {
            file.setWritable(true);
        }
    }

    @Test
    void saveDetachedWorkAsTest() throws DeserialisationException, SerialisationException {
        Framework framework = Framework.getInstance();
        WorkspaceEntry we = framework.loadDetachedWork(file);
        File otherFile = new File(file.getParentFile(), "other.stg.work");
        framework.saveWork(we, otherFile);
        Assertions.assertTrue(otherFile.exists());
        Assertions.assertEquals(otherFile, framework.getWorkspace().getFile(we));
        Assertions.assertEquals("other.stg", we.getTitle());
        Assertions.assertNull(framework.getWorkspace().getWork(otherFile));
    }

    @Test
    void saveRegisteredWorkAsDetachedTest() throws DeserialisationException {
        Framework framework = Framework.getInstance();
        WorkspaceEntry we = framework.loadWork(file, false);
        Assertions.assertThrows(IllegalStateException.class, () -> we.saveDetached(file));
        WorkspaceUtils.closeFileIfOpen(file);
    }

    @Test
    void titledDetachedWorkTest() throws DeserialisationException {
        Framework framework = Framework.getInstance();
        Workspace workspace = framework.getWorkspace();
        WorkspaceEntry loadedWe = framework.loadDetachedWork(file);
        WorkspaceEntry we = WorkspaceEntry.createDetached("component", loadedWe.getModelEntry());
        Assertions.assertEquals("component", we.getTitle());
        Assertions.assertNull(we.getWorkspacePath());
        Assertions.assertNull(workspace.getFile(we));
        Assertions.assertFalse(we.isChanged());

        org.workcraft.gui.workspace.Path<String> path = org.workcraft.gui.workspace.Path.append(
                org.workcraft.gui.workspace.Path.root("circuit"), "component");

        framework.attachWork(we, path);
        Assertions.assertSame(we, workspace.getWork(path));
        Assertions.assertEquals(path, we.getWorkspacePath());
        Assertions.assertEquals("component", we.getTitle());
        framework.closeWork(we);
        Assertions.assertNull(workspace.getWork(path));
    }

    @Test
    void attachWorkTest() throws DeserialisationException {
        Framework framework = Framework.getInstance();
        Workspace workspace = framework.getWorkspace();
        WorkspaceEntry we = framework.loadDetachedWork(file);
        framework.attachWork(we);
        Assertions.assertSame(we, workspace.getWork(file));
        Assertions.assertEquals(file, workspace.getFile(we));
        // The workspace is now the only holder of its file
        Assertions.assertNull(we.getDetachedFile());
        // Title now comes from the workspace path, which may be suffixed if the name is already mounted
        Assertions.assertEquals(workspace.getPath(file), we.getWorkspacePath());
        WorkspaceUtils.closeFileIfOpen(file);
    }

    @Test
    void attachWorkWithParentTest() throws DeserialisationException {
        Framework framework = Framework.getInstance();
        WorkspaceEntry parent = framework.loadWork(file, false);
        WorkspaceEntry we = WorkspaceEntry.createDetached("part", parent.getModelEntry());
        Assertions.assertNull(we.getParentWork());

        org.workcraft.gui.workspace.Path<String> path = org.workcraft.gui.workspace.Path.append(
                org.workcraft.gui.workspace.Path.root("parent"), "part");

        framework.attachWork(we, path, parent);
        Assertions.assertSame(parent, we.getParentWork());
        Assertions.assertNull(parent.getParentWork());
        // The link lasts only while the work is loaded
        framework.closeWork(we);
        Assertions.assertNull(we.getParentWork());
        framework.closeWork(parent);
    }

}
