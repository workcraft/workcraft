package org.workcraft.plugins;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.workcraft.Framework;
import org.workcraft.exceptions.DeserialisationException;
import org.workcraft.exceptions.OperationCancelledException;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

class CompatibilityManagerTests {

    @BeforeAll
    static void init() {
        Framework.getInstance().init();
    }

    @Test
    void fileOfNewerVersionIsReadWithoutUser(@TempDir File dir)
            throws IOException, DeserialisationException, OperationCancelledException {

        File file = new File(dir, "newer.work");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(file.toPath()))) {
            zip.putNextEntry(new ZipEntry("meta"));
            zip.write("<compatibility major=\"999\" minor=\"0\" revision=\"0\" status=\"\"/>"
                    .getBytes(StandardCharsets.UTF_8));
        }

        try (InputStream is = Framework.getInstance().getCompatibilityManager().process(file)) {
            Assertions.assertNotNull(is);
        }
    }

}
