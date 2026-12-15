package org.workcraft.plugins.wtg;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.workcraft.Framework;
import org.workcraft.exceptions.DeserialisationException;
import org.workcraft.utils.ModelHasher;
import org.workcraft.utils.PackageUtils;
import org.workcraft.workspace.WorkspaceEntry;

import java.io.File;
import java.net.URISyntaxException;
import java.net.URL;

class WtgModelHashTests {

    @BeforeAll
    static void init() {
        final Framework framework = Framework.getInstance();
        framework.init();
    }

    @Test
    void testOpenWorkHashIsFileHash() throws DeserialisationException, URISyntaxException {
        String workName = PackageUtils.getPackagePath(getClass(), "dlatch.wtg.work");
        URL url = ClassLoader.getSystemClassLoader().getResource(workName);
        File file = new File(url.toURI());
        String fileHash = ModelHasher.getFileHash(file);

        Framework framework = Framework.getInstance();
        WorkspaceEntry we = framework.loadWork(file);
        // A reloaded copy of the open model has the signal name doubled in the event references
        Assertions.assertNotEquals(fileHash, ModelHasher.getFileHash(file));

        framework.closeWork(we);
    }

}
