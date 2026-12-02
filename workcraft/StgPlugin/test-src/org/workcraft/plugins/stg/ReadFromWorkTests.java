package org.workcraft.plugins.stg;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.workcraft.Framework;
import org.workcraft.exceptions.DeserialisationException;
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

class ReadFromWorkTests {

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
    void unloadedWorkTest() throws DeserialisationException {
        Workspace workspace = Framework.getInstance().getWorkspace();
        int count = WorkspaceUtils.readFromWork(file, we -> WorkspaceUtils.getAs(we, Stg.class).getSignalTransitions().size());
        Assertions.assertTrue(count > 0);
        Assertions.assertNull(workspace.getWork(file));
        Assertions.assertNull(workspace.getPath(file));
    }

    @Test
    void loadedWorkTest() throws DeserialisationException {
        Framework framework = Framework.getInstance();
        WorkspaceEntry loadedWe = framework.loadWork(file, false);
        WorkspaceEntry readWe = WorkspaceUtils.readFromWork(file, we -> we);
        Assertions.assertSame(loadedWe, readWe);
        Assertions.assertSame(loadedWe, framework.getWorkspace().getWork(file));
        framework.closeWork(loadedWe);
    }

    @Test
    void throwingReaderTest() {
        Workspace workspace = Framework.getInstance().getWorkspace();
        Assertions.assertThrows(IllegalStateException.class, () -> WorkspaceUtils.readFromWork(file, we -> {
            throw new IllegalStateException("Reader error");
        }));

        Assertions.assertNull(workspace.getWork(file));
        Assertions.assertNull(workspace.getPath(file));
    }

    @Test
    void unreadableFileTest() throws IOException {
        Files.writeString(file.toPath(), "not a work file");
        Workspace workspace = Framework.getInstance().getWorkspace();
        Assertions.assertThrows(DeserialisationException.class, () -> WorkspaceUtils.readFromWork(file, we -> we));
        Assertions.assertNull(workspace.getWork(file));
        Assertions.assertNull(workspace.getPath(file));
    }

}
