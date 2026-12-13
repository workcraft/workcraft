package org.workcraft.utils;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

class XmlUtilsTests {

    private static final String E_ACUTE = Character.toString(0x00E9);
    private static final String GRINNING_FACE = Character.toString(0x1F600);
    private static final String BELL = Character.toString(0x0007);

    private static Document createDocument(String rootName) {
        Document doc = XmlUtils.createDocument();
        doc.appendChild(doc.createElement(rootName));
        return doc;
    }

    private static Document createRichDocument() {
        Document doc = createDocument("root");
        Element root = doc.getDocumentElement();
        root.setAttribute("name", "a \"b\" & c");
        Element child = XmlUtils.createChildElement("child", root);
        child.setTextContent("x < y & " + E_ACUTE + " " + GRINNING_FACE + "\r\n");
        XmlUtils.createChildElement("empty", root);
        return doc;
    }

    // The exact output, so that a change of the written format is deliberate
    @Test
    void testWriteDocument() throws IOException {
        ByteArrayOutputStream os = new ByteArrayOutputStream();
        XmlUtils.writeDocument(createRichDocument(), os);
        String nl = System.lineSeparator();
        String expected = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"no\"?>" + nl
                + "<root name=\"a &quot;b&quot; &amp; c\">" + nl
                + "  <child>x &lt; y &amp; " + E_ACUTE + " &#128512;&#13;" + nl + "</child>" + nl
                + "  <empty/>" + nl
                + "</root>" + nl;

        Assertions.assertArrayEquals(expected.getBytes(StandardCharsets.UTF_8), os.toByteArray());
    }

    @Test
    void testWriteDocumentInvalidCharacter() {
        Document doc = createDocument("root");
        doc.getDocumentElement().setTextContent(BELL);
        Assertions.assertThrows(IOException.class, () -> XmlUtils.writeDocument(doc, new ByteArrayOutputStream()));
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

    @Test
    void testSaveDocumentParentIsFile(@TempDir Path dir) throws IOException {
        Path parent = Files.writeString(dir.resolve("parent"), "old");
        File file = parent.resolve("data.xml").toFile();
        Assertions.assertThrows(IOException.class, () -> XmlUtils.saveDocument(createDocument("new"), file));
        Assertions.assertEquals("old", Files.readString(parent));
    }

    @Test
    void testSaveDocumentInvalidCharacter(@TempDir Path dir) throws IOException {
        File file = dir.resolve("data.xml").toFile();
        Files.writeString(file.toPath(), "old");
        Document doc = createDocument("new");
        doc.getDocumentElement().setTextContent(BELL);
        Assertions.assertThrows(IOException.class, () -> XmlUtils.saveDocument(doc, file));
        Assertions.assertEquals("old", Files.readString(file.toPath()));
    }

}
