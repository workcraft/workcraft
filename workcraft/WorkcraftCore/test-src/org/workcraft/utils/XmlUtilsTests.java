package org.workcraft.utils;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

class XmlUtilsTests {

    private static final String E_ACUTE = Character.toString(0x00E9);
    private static final String GRINNING_FACE = Character.toString(0x1F600);
    private static final String BELL = Character.toString(0x0007);
    private static final String NONCHARACTER = Character.toString(0xFFFE);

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

    private static Document parse(DocumentBuilder builder, String xml) throws IOException, SAXException {
        return builder.parse(new InputSource(new StringReader(xml)));
    }

    // The JDK parser decides what can be loaded back, so the check must accept exactly the characters it accepts
    @Test
    void testValidCodePointsMatchParser() throws Exception {
        DocumentBuilder builder = DocumentBuilderFactory.newInstance().newDocumentBuilder();
        // Fail without printing each error
        builder.setErrorHandler(new DefaultHandler());
        StringBuilder references = new StringBuilder("<r>");
        StringBuilder expected = new StringBuilder();
        int invalidCount = 0;
        for (int c = 0; c <= Character.MAX_CODE_POINT; c++) {
            String reference = String.format("&#x%X;", c);
            if (XmlUtils.isValidCodePoint(c)) {
                references.append(reference);
                expected.appendCodePoint(c);
            } else {
                String xml = "<r>" + reference + "</r>";
                Assertions.assertThrows(SAXException.class, () -> parse(builder, xml), xml);
                invalidCount++;
            }
        }
        references.append("</r>");
        Document doc = parse(builder, references.toString());

        assertSameText(expected.toString(), doc.getDocumentElement().getTextContent());
        Assertions.assertEquals(29 + 2048 + 2, invalidCount);
    }

    @Test
    void testWriteDocumentValidCharacters() throws IOException, SAXException {
        StringBuilder text = new StringBuilder();
        for (int c = 0; c <= Character.MAX_CODE_POINT; c++) {
            if (XmlUtils.isValidCodePoint(c)) {
                text.appendCodePoint(c);
            }
        }
        Document doc = createDocument("root");
        doc.getDocumentElement().setAttribute("text", text.toString());
        XmlUtils.createChildElement("child", doc.getDocumentElement()).setTextContent(text.toString());
        ByteArrayOutputStream os = new ByteArrayOutputStream();
        XmlUtils.writeDocument(doc, os);
        Element root = XmlUtils.loadDocument(new ByteArrayInputStream(os.toByteArray())).getDocumentElement();

        assertSameText(text.toString(), root.getAttribute("text"));
        assertSameText(text.toString(), XmlUtils.getChildElement("child", root).getTextContent());
    }

    // Report only the first difference, as the texts are too long for the assertion message
    private static void assertSameText(String expected, String actual) {
        int index = 0;
        while ((index < expected.length()) && (index < actual.length())
                && (expected.charAt(index) == actual.charAt(index))) {
            index++;
        }
        if ((index < expected.length()) || (index < actual.length())) {
            String expectedChar = index < expected.length() ? String.format("%04X", (int) expected.charAt(index)) : "end";
            String actualChar = index < actual.length() ? String.format("%04X", (int) actual.charAt(index)) : "end";
            Assertions.fail("Texts differ at index " + index + ": expected " + expectedChar + ", actual " + actualChar);
        }
    }

    @Test
    void testWriteDocumentInvalidCharacters() {
        for (int c = 0; c <= Character.MAX_CODE_POINT; c++) {
            if (!XmlUtils.isValidCodePoint(c)) {
                String text = "a" + Character.toString(c) + "b";
                Document textDoc = createDocument("root");
                textDoc.getDocumentElement().setTextContent(text);
                Assertions.assertThrows(IOException.class,
                        () -> XmlUtils.writeDocument(textDoc, new ByteArrayOutputStream()));

                Document attributeDoc = createDocument("root");
                XmlUtils.createChildElement("child", attributeDoc.getDocumentElement()).setAttribute("a", text);
                Assertions.assertThrows(IOException.class,
                        () -> XmlUtils.writeDocument(attributeDoc, new ByteArrayOutputStream()));
            }
        }
        // Surrogates in the wrong order are two lone surrogates
        Document doc = createDocument("root");
        doc.getDocumentElement().appendChild(doc.createComment("\uDC00\uD800"));
        Assertions.assertThrows(IOException.class, () -> XmlUtils.writeDocument(doc, new ByteArrayOutputStream()));
    }

    @Test
    void testGetTextError() {
        Assertions.assertNull(XmlUtils.getTextError(null));
        Assertions.assertNull(XmlUtils.getTextError("a\tb\r\n" + GRINNING_FACE));
        Assertions.assertEquals("Character U+0007 is not allowed in text", XmlUtils.getTextError("a" + BELL));
        Assertions.assertEquals("Character U+D800 is not allowed in text", XmlUtils.getTextError("\uD800a"));
    }

    @Test
    void testRemoveInvalidCharacters() {
        Assertions.assertNull(XmlUtils.removeInvalidCharacters(null));
        String text = "a" + GRINNING_FACE;
        Assertions.assertSame(text, XmlUtils.removeInvalidCharacters(text));
        Assertions.assertEquals(text, XmlUtils.removeInvalidCharacters(BELL + "a" + NONCHARACTER + "\uD800" + GRINNING_FACE));
    }

    @Test
    void testRemoveInvalidCharactersFromDocument() {
        Document doc = createDocument("root");
        Element root = doc.getDocumentElement();
        root.setTextContent("a" + BELL + "b");
        Element child = XmlUtils.createChildElement("child", root);
        child.setAttribute("x", BELL + "y" + GRINNING_FACE);
        child.appendChild(doc.createComment("c" + BELL));
        Assertions.assertTrue(XmlUtils.removeInvalidCharactersInTree(doc));
        Assertions.assertEquals("y" + GRINNING_FACE, child.getAttribute("x"));
        Assertions.assertEquals("c", child.getFirstChild().getNodeValue());
        Assertions.assertEquals("ab", root.getFirstChild().getNodeValue());
        Assertions.assertFalse(XmlUtils.removeInvalidCharactersInTree(doc));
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
