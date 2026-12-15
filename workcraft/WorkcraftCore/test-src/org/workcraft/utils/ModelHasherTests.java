package org.workcraft.utils;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.workcraft.Framework;
import org.workcraft.dom.math.MathGroup;
import org.workcraft.dom.visual.MockMathModel;
import org.workcraft.workspace.ModelEntry;
import org.xml.sax.SAXException;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

class ModelHasherTests {

    private static final String E_ACUTE = Character.toString(0x00E9);
    private static final String GRINNING_FACE = Character.toString(0x1F600);

    @BeforeAll
    static void init() {
        Framework.getInstance().init();
    }

    // Stored results hold these hashes, so they must not change; the title is not hashed
    @Test
    void testMathHash() {
        MockMathModel model = new MockMathModel();
        model.setTitle("a");
        String hash = "cb02d9e24b05c60f0ed16c3b66c7cc01026b179607a7e5c1db1bea350d53a98d";
        Assertions.assertEquals(hash, ModelHasher.getMathHash(new ModelEntry(null, model)));

        model.setTitle("b");
        Assertions.assertEquals(hash, ModelHasher.getMathHash(new ModelEntry(null, model)));

        model.add(new MathGroup());
        Assertions.assertEquals("1a6f94e90de90115a3fbf3263166487acec9debe87a50f38881eb925d0759b29",
                ModelHasher.getMathHash(new ModelEntry(null, model)));
    }

    // Stored results hold such hashes; a null part counts as empty, and each part is prefixed with its length
    @Test
    void testHashOfParts() {
        Assertions.assertEquals("c4855ea937d9bc672a18f1a2318fd6dc7dd449d0dd34f06cea68e8f1a5d0ae34",
                ModelHasher.getHash("a", null));
    }

    // Model hashes are computed from this text, so it must not change
    @Test
    void testCanonicalText() {
        Document doc = XmlUtils.createDocument();
        Element root = XmlUtils.createChildElement("model", doc);
        root.setAttribute("ref", "");
        root.setAttribute("class", "a \"b\" & <c>");
        Element child = XmlUtils.createChildElement("node", root);
        child.setTextContent("x < y & z > " + E_ACUTE + GRINNING_FACE + "\t\r\n");
        XmlUtils.createChildElement("empty", root).setAttribute("value", "1\t2\r\n3");
        String expected = "<model class=\"a &quot;b&quot; &amp; &lt;c&gt;\" ref=\"\">"
                + "<node>x &lt; y &amp; z &gt; " + E_ACUTE + GRINNING_FACE + "&#9;&#13;&#10;</node>"
                + "<empty value=\"1&#9;2&#13;&#10;3\"/>"
                + "</model>";

        Assertions.assertEquals(expected, ModelHasher.getCanonicalText(doc));
    }

    // Paths are absolute in a loaded model, so they would make the hash depend on the location of the work
    @Test
    void testFilePathsExcluded() throws IOException, SAXException {
        String xml = "<model><root>"
                + "<property class=\"org.workcraft.dom.references.FileReference\" name=\"refinement\" path=\"/a/r.work\"/>"
                + "<property class=\"java.io.File\" name=\"file\" path=\"/a/f.work\"/>"
                + "<property class=\"java.lang.String\" name=\"path\" value=\"/a/s.work\"/>"
                + "</root></model>";

        String expected = "<model><root>"
                + "<property class=\"org.workcraft.dom.references.FileReference\" name=\"refinement\"/>"
                + "<property class=\"java.io.File\" name=\"file\"/>"
                + "<property class=\"java.lang.String\" name=\"path\" value=\"/a/s.work\"/>"
                + "</root></model>";

        Assertions.assertEquals(expected, ModelHasher.getSemanticText(XmlUtils.createDocument(xml)));
    }

    // The hash is computed from the serialised document directly, and must be the same as for the saved file
    @Test
    void testSemanticTextSameAfterSaveAndLoad() throws IOException, SAXException {
        Document doc = createEdgeCaseDocument();
        ByteArrayOutputStream os = new ByteArrayOutputStream();
        XmlUtils.writeDocument(doc, os);
        Document loaded = XmlUtils.loadDocument(new ByteArrayInputStream(os.toByteArray()));

        Assertions.assertEquals(ModelHasher.getSemanticText(loaded), ModelHasher.getSemanticText(doc));
    }

    @Test
    void testSemanticHashOfSemanticText() throws IOException, NoSuchAlgorithmException {
        byte[] text = ModelHasher.getSemanticText(createEdgeCaseDocument()).getBytes(StandardCharsets.UTF_8);
        String expected = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text));

        Assertions.assertEquals(expected, ModelHasher.getSemanticHash(createEdgeCaseDocument()));
    }

    private static Document createEdgeCaseDocument() {
        Document doc = XmlUtils.createDocument();
        Element model = XmlUtils.createChildElement("model", doc);
        Element abstractModel = XmlUtils.createChildElement("AbstractModel", model);
        Element title = XmlUtils.createChildElement("property", abstractModel);
        title.setAttribute("name", "title");
        title.setAttribute("value", "t");
        Element root = XmlUtils.createChildElement("root", model);
        Element comment = XmlUtils.createChildElement("node", root);
        comment.setAttribute("class", "org.workcraft.dom.math.CommentNode");
        Element file = XmlUtils.createChildElement("property", root);
        file.setAttribute("class", "java.io.File");
        file.setAttribute("path", "/a/f.work");
        Element property = XmlUtils.createChildElement("property", root);
        property.setAttribute("enum-class", "E");
        property.setAttribute("value", "1\t2\r\n3 " + E_ACUTE + GRINNING_FACE);
        property.setAttribute("empty", "");
        XmlUtils.createChildElement("text", root).setTextContent("x < y\t\r\n\r" + E_ACUTE + GRINNING_FACE);
        XmlUtils.createChildElement("blank", root).setTextContent("  ");
        Element emptyText = XmlUtils.createChildElement("empty", root);
        emptyText.appendChild(doc.createTextNode(""));
        Element splitText = XmlUtils.createChildElement("split", root);
        splitText.appendChild(doc.createTextNode("a"));
        splitText.appendChild(doc.createTextNode("b"));
        return doc;
    }

}
