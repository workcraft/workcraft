package org.workcraft.utils;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.w3c.dom.Document;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

class XmlUtilsTests {

    private static Document createDocument(String rootName) {
        Document doc = XmlUtils.createDocument();
        doc.appendChild(doc.createElement(rootName));
        return doc;
    }

    @Test
    void testSaveDocument(@TempDir Path dir) throws IOException {
        File file = dir.resolve("sub").resolve("data.xml").toFile();
        XmlUtils.saveDocument(createDocument("old"), file);
        XmlUtils.saveDocument(createDocument("new"), file);
        Assertions.assertTrue(Files.readString(file.toPath()).contains("<new/>"));
    }

    @Test
    void testSaveDocumentReadOnly(@TempDir Path dir) throws IOException {
        File file = dir.resolve("data.xml").toFile();
        Files.writeString(file.toPath(), "old");
        Assertions.assertTrue(file.setWritable(false));
        try {
            Assertions.assertThrows(IOException.class, () -> XmlUtils.saveDocument(createDocument("new"), file));
            Assertions.assertEquals("old", Files.readString(file.toPath()));
        } finally {
            file.setWritable(true);
        }
    }

    @Test
    void testSaveDocumentHardLink(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("data.xml");
        Files.writeString(file, "old");
        Path link = Files.createLink(dir.resolve("link.xml"), file);
        XmlUtils.saveDocument(createDocument("new"), link.toFile());
        Assertions.assertTrue(Files.isSameFile(file, link));
        Assertions.assertTrue(Files.readString(file).contains("<new/>"));
    }

}
