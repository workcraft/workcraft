package org.workcraft.utils;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.xml.sax.SAXException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

class ModelHasherTests {

    private static final String E_ACUTE = Character.toString(0x00E9);
    private static final String GRINNING_FACE = Character.toString(0x1F600);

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

        byte[] bytes = ModelHasher.excludeNonSemantics(xml.getBytes(StandardCharsets.UTF_8));
        Assertions.assertEquals(expected, new String(bytes, StandardCharsets.UTF_8));
    }

}
