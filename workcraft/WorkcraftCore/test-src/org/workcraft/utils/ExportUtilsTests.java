package org.workcraft.utils;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.workcraft.dom.Model;
import org.workcraft.exceptions.SerialisationException;
import org.workcraft.interop.Exporter;
import org.workcraft.interop.Format;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

class ExportUtilsTests {

    private static Exporter createExporter(String text, boolean fail) {
        return new Exporter() {
            @Override
            public Format getFormat() {
                return null;
            }

            @Override
            public boolean isCompatible(Model<?, ?> model) {
                return true;
            }

            @Override
            public void serialise(Model<?, ?> model, OutputStream out) throws SerialisationException {
                try {
                    out.write(text.getBytes(StandardCharsets.UTF_8));
                } catch (IOException e) {
                    throw new SerialisationException(e);
                }
                if (fail) {
                    throw new SerialisationException("Serialisation failure");
                }
            }
        };
    }

    @Test
    void testExportFailure(@TempDir Path dir) throws IOException, SerialisationException {
        File file = dir.resolve("data.txt").toFile();

        // A file created by the failed export is removed
        Assertions.assertThrows(SerialisationException.class,
                () -> ExportUtils.exportToFile(createExporter("partial", true), null, file));

        Assertions.assertFalse(file.exists());

        // An existing file is kept intact
        ExportUtils.exportToFile(createExporter("old", false), null, file);
        Assertions.assertThrows(SerialisationException.class,
                () -> ExportUtils.exportToFile(createExporter("partial", true), null, file));

        Assertions.assertEquals("old", Files.readString(file.toPath()));
    }

    @Test
    void testExportReadOnly(@TempDir Path dir) throws IOException {
        File file = dir.resolve("data.txt").toFile();
        Files.writeString(file.toPath(), "old");
        Assertions.assertTrue(file.setWritable(false));
        try {
            Assertions.assertThrows(SerialisationException.class,
                    () -> ExportUtils.exportToFile(createExporter("new", false), null, file));

            Assertions.assertEquals("old", Files.readString(file.toPath()));
        } finally {
            file.setWritable(true);
        }
    }

    @Test
    void testExportHardLink(@TempDir Path dir) throws IOException, SerialisationException {
        Path file = dir.resolve("data.txt");
        Files.writeString(file, "old");
        Path link = Files.createLink(dir.resolve("link.txt"), file);
        ExportUtils.exportToFile(createExporter("new", false), null, link.toFile());
        Assertions.assertTrue(Files.isSameFile(file, link));
        Assertions.assertEquals("new", Files.readString(file));
    }

}
