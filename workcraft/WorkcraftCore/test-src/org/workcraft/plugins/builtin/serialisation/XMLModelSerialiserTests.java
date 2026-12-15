package org.workcraft.plugins.builtin.serialisation;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.workcraft.Framework;
import org.workcraft.dom.visual.MockMathModel;
import org.workcraft.exceptions.SerialisationException;
import org.workcraft.utils.XmlUtils;
import org.xml.sax.SAXException;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

class XMLModelSerialiserTests {

    @BeforeAll
    static void init() {
        Framework.getInstance().init();
    }

    @Test
    void testSerialise() throws SerialisationException, IOException, SAXException {
        MockMathModel model = new MockMathModel();
        model.setTitle("a");
        XMLModelSerialiser serialiser = new XMLModelSerialiser(Framework.getInstance().getPluginManager());
        ByteArrayOutputStream os = new ByteArrayOutputStream();
        Assertions.assertNotNull(serialiser.serialise(model, os, null));

        Document document = XmlUtils.loadDocument(new ByteArrayInputStream(os.toByteArray()));
        Element modelElement = document.getDocumentElement();
        Assertions.assertEquals("model", modelElement.getTagName());
        Element abstractModelElement = XmlUtils.getChildElement("AbstractModel", modelElement);
        Element titleElement = XmlUtils.getChildElement("property", abstractModelElement);
        Assertions.assertEquals("a", titleElement.getAttribute("value"));
        Assertions.assertNotNull(XmlUtils.getChildElement("root", modelElement));
    }

}
