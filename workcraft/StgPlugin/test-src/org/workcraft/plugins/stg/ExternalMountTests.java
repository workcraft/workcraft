package org.workcraft.plugins.stg;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.workcraft.Framework;
import org.workcraft.exceptions.DeserialisationException;
import org.workcraft.exceptions.SerialisationException;
import org.workcraft.utils.PackageUtils;
import org.workcraft.workspace.Workspace;
import org.workcraft.workspace.WorkspaceEntry;

import java.io.File;
import java.io.IOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

class ExternalMountTests {

    @BeforeAll
    static void init() {
        Framework.getInstance().init();
    }

    @Test
    void closeWorkRemovesExternalMountTest(@TempDir Path dir)
            throws IOException, URISyntaxException, DeserialisationException {

        // Two files of the same name in different directories (a name no other test uses)
        String workPath = PackageUtils.getPackagePath(getClass(), "celement.stg.work");
        URL url = ClassLoader.getSystemClassLoader().getResource(workPath);
        Path src = Path.of(url.toURI());
        String fileName = "external-mount.stg.work";
        File file1 = Files.copy(src, Files.createDirectory(dir.resolve("one")).resolve(fileName)).toFile();
        File file2 = Files.copy(src, Files.createDirectory(dir.resolve("two")).resolve(fileName)).toFile();

        Framework framework = Framework.getInstance();
        Workspace workspace = framework.getWorkspace();
        WorkspaceEntry we1 = framework.loadWork(file1, false);
        Assertions.assertNotNull(workspace.getPath(file1));

        framework.closeWork(we1);
        Assertions.assertNull(workspace.getPath(file1));

        // The name is free again, so the other file gets the same path rather than a suffixed one
        WorkspaceEntry we2 = framework.loadWork(file2, false);
        Assertions.assertEquals("external-mount.stg", we2.getTitle());
        framework.closeWork(we2);
        Assertions.assertNull(workspace.getPath(file2));
    }

    @Test
    void saveAsRemovesExternalMountTest(@TempDir Path dir)
            throws IOException, URISyntaxException, DeserialisationException, SerialisationException {

        String workPath = PackageUtils.getPackagePath(getClass(), "celement.stg.work");
        URL url = ClassLoader.getSystemClassLoader().getResource(workPath);
        File file = Files.copy(Path.of(url.toURI()), dir.resolve("external-save-as.stg.work")).toFile();
        File otherFile = dir.resolve("external-save-as-copy.stg.work").toFile();

        Framework framework = Framework.getInstance();
        Workspace workspace = framework.getWorkspace();
        WorkspaceEntry we = framework.loadWork(file, false);
        framework.saveWork(we, otherFile);

        // The work is listed once, under its new file, and the old file is not left mounted
        Assertions.assertNull(workspace.getPath(file));
        Assertions.assertEquals(workspace.getPath(otherFile), we.getWorkspacePath());
        Assertions.assertEquals(1, workspace.getWorks().stream().filter(e -> e == we).count());
        framework.closeWork(we);
        Assertions.assertNull(workspace.getPath(otherFile));
    }

    @Test
    void failedSaveAsKeepsMountTest(@TempDir Path dir)
            throws IOException, URISyntaxException, DeserialisationException {

        String workPath = PackageUtils.getPackagePath(getClass(), "celement.stg.work");
        URL url = ClassLoader.getSystemClassLoader().getResource(workPath);
        File file = Files.copy(Path.of(url.toURI()), dir.resolve("external-failed-save-as.stg.work")).toFile();
        // A regular file in place of the directory, so the directory cannot be created and writing fails
        Path blocker = Files.createFile(dir.resolve("blocker"));
        File otherFile = blocker.resolve("external-failed-save-as-copy.stg.work").toFile();

        Framework framework = Framework.getInstance();
        Workspace workspace = framework.getWorkspace();
        WorkspaceEntry we = framework.loadWork(file, false);
        Assertions.assertThrows(SerialisationException.class, () -> framework.saveWork(we, otherFile));

        // The work stays at its old file, and the new one is not mounted
        Assertions.assertEquals(workspace.getPath(file), we.getWorkspacePath());
        Assertions.assertNull(workspace.getPath(otherFile));
        framework.closeWork(we);
        Assertions.assertNull(workspace.getPath(file));
    }

    @Test
    void nestedLinkTest(@TempDir Path dir) throws IOException, URISyntaxException, DeserialisationException {
        String workPath = PackageUtils.getPackagePath(getClass(), "celement.stg.work");
        URL url = ClassLoader.getSystemClassLoader().getResource(workPath);
        Path subDir = Files.createDirectories(dir.resolve("outer/inner"));
        File file = Files.copy(Path.of(url.toURI()), subDir.resolve("external-nested.stg.work")).toFile();

        Framework framework = Framework.getInstance();
        Workspace workspace = framework.getWorkspace();
        org.workcraft.gui.workspace.Path<String> outerPath = org.workcraft.gui.workspace.Path.root("nested-outer");
        org.workcraft.gui.workspace.Path<String> innerPath = org.workcraft.gui.workspace.Path.root("nested-inner");

        // A directory inside a linked one may be linked too, but the same directory only once
        workspace.addMount(outerPath, dir.resolve("outer").toFile(), false);
        workspace.addMount(innerPath, subDir.toFile(), false);
        Assertions.assertTrue(workspace.getPermanentMountPaths().containsAll(List.of(outerPath, innerPath)));
        Assertions.assertThrows(RuntimeException.class,
                () -> workspace.addMount(org.workcraft.gui.workspace.Path.root("nested-again"), subDir.toFile(), false));

        // A file in both is still opened as any other file
        WorkspaceEntry we = framework.loadWork(file, false);
        Assertions.assertEquals(org.workcraft.gui.workspace.Path.root(Workspace.EXTERNAL_PATH),
                we.getWorkspacePath().getParent());

        framework.closeWork(we);
        workspace.removePermanentMount(innerPath);
        workspace.removePermanentMount(outerPath);
    }

    @Test
    void linkedFileMountedOnItsOwnTest(@TempDir Path dir)
            throws IOException, URISyntaxException, DeserialisationException {

        String workPath = PackageUtils.getPackagePath(getClass(), "celement.stg.work");
        URL url = ClassLoader.getSystemClassLoader().getResource(workPath);
        Path linkedDir = Files.createDirectories(dir.resolve("linked/sub"));
        File file = Files.copy(Path.of(url.toURI()), linkedDir.resolve("external-linked.stg.work")).toFile();

        Framework framework = Framework.getInstance();
        Workspace workspace = framework.getWorkspace();
        org.workcraft.gui.workspace.Path<String> linkPath = org.workcraft.gui.workspace.Path.root("external-linked");
        workspace.addMount(linkPath, dir.resolve("linked").toFile(), false);

        // A file from a linked directory is opened as any other file, so it does not depend on the link
        WorkspaceEntry we = framework.loadWork(file, false);
        org.workcraft.gui.workspace.Path<String> workspacePath = we.getWorkspacePath();
        Assertions.assertEquals(org.workcraft.gui.workspace.Path.root(Workspace.EXTERNAL_PATH),
                workspacePath.getParent());

        Assertions.assertEquals(we, workspace.getWork(file));
        workspace.removePermanentMount(linkPath);
        Assertions.assertFalse(workspace.getPermanentMountPaths().contains(linkPath));
        Assertions.assertEquals(workspacePath, we.getWorkspacePath());
        Assertions.assertEquals(file.getAbsoluteFile(), workspace.getFile(we).getAbsoluteFile());
        framework.closeWork(we);
        Assertions.assertNull(workspace.getPath(file));
    }

}
