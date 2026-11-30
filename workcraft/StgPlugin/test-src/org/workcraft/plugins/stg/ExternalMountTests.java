package org.workcraft.plugins.stg;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.workcraft.Framework;
import org.workcraft.exceptions.DeserialisationException;
import org.workcraft.utils.PackageUtils;
import org.workcraft.workspace.Workspace;
import org.workcraft.workspace.WorkspaceEntry;

import java.io.File;
import java.io.IOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;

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

}
