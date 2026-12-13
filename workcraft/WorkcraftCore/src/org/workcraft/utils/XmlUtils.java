package org.workcraft.utils;

import org.w3c.dom.CharacterData;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.workcraft.types.Pair;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerException;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.*;
import java.nio.file.Files;
import java.util.Collection;
import java.util.LinkedList;
import java.util.List;
import java.util.stream.Collectors;

public class XmlUtils {

    private static final DocumentBuilderFactory DOCUMENT_BUILDER_FACTORY = DocumentBuilderFactory.newInstance();

    private static final String LIST_ELEMENT = "list";
    private static final String ITEM_ELEMENT = "item";
    private static final String PAIR_ELEMENT = "pair";
    private static final String FIRST_PAIR_ATTRIBUTE = "first";
    private static final String SECOND_PAIR_ATTRIBUTE = "second";

    private static String getAttribute(Element element, String attributeName) {
        return (element == null) || !element.hasAttribute(attributeName) ? null : element.getAttribute(attributeName);
    }

    public static String readTextAttribute(Element element, String attributeName, String defaultValue) {
        String attribute = getAttribute(element, attributeName);
        return attribute == null ? defaultValue : attribute;
    }

    public static int readIntAttribute(Element element, String attributeName, int defaultValue) {
        return ParseUtils.parseInt(getAttribute(element, attributeName), defaultValue);
    }

    public static boolean readBooleanAttribute(Element element, String attributeName, boolean defaultValue) {
        return ParseUtils.parseBoolean(getAttribute(element, attributeName), defaultValue);
    }

    public static <T extends Enum<T>> T readEnumAttribute(Element element, String attributeName, Class<T> enumType, T defaultValue) {
        return ParseUtils.parseEnum(getAttribute(element, attributeName), enumType, defaultValue);
    }

    public static List<Element> getChildElements(String elementName, Element parent) {
        LinkedList<Element> result = new LinkedList<>();
        if (parent != null) {
            NodeList nodes = parent.getChildNodes();
            for (int i = 0; i < nodes.getLength(); i++) {
                Node node = nodes.item(i);
                if ((node.getNodeType() == Node.ELEMENT_NODE) && elementName.equals(node.getNodeName())) {
                    result.add((Element) node);
                }
            }
        }
        return result;
    }

    public static Element getChildElement(String elementName, Element parent) {
        if (parent != null) {
            NodeList nodes = parent.getChildNodes();
            for (int i = 0; i < nodes.getLength(); i++) {
                Node node = nodes.item(i);
                if ((node.getNodeType() == Node.ELEMENT_NODE) && elementName.equals(node.getNodeName())) {
                    return (Element) node;
                }
            }
        }
        return null;
    }

    public static Element createChildElement(String elementName, Document document) {
        Element result = document.createElement(elementName);
        document.appendChild(result);
        return result;
    }

    public static Element createChildElement(String elementName, Element parent) {
        Document document = parent.getOwnerDocument();
        Element result = document.createElement(elementName);
        parent.appendChild(result);
        return result;
    }

    private static DocumentBuilder createDocumentBuilder() {
        // Creation of the factory is slow, and the same one is used for all documents
        synchronized (DOCUMENT_BUILDER_FACTORY) {
            try {
                return DOCUMENT_BUILDER_FACTORY.newDocumentBuilder();
            } catch (ParserConfigurationException e) {
                throw new RuntimeException(e);
            }
        }
    }

    public static Document createDocument() {
        return createDocumentBuilder().newDocument();
    }

    public static Document createDocument(String xml) throws IOException, SAXException {
        return createDocumentBuilder().parse(new InputSource(new StringReader(xml)));
    }

    public static Document loadDocument(File file) throws IOException, SAXException {
        return createDocumentBuilder().parse(file);
    }

    public static Document loadDocument(InputStream is) throws IOException, SAXException {
        return createDocumentBuilder().parse(is);
    }

    /**
     * Check whether a code point is allowed in an XML 1.0 document (the Char production of the specification).
     * A lone surrogate is not allowed, while a surrogate pair is a single code point above 0xFFFF.
     */
    public static boolean isValidCodePoint(int codePoint) {
        return (codePoint == 0x9) || (codePoint == 0xA) || (codePoint == 0xD)
                || ((codePoint >= 0x20) && (codePoint <= 0xD7FF))
                || ((codePoint >= 0xE000) && (codePoint <= 0xFFFD))
                || ((codePoint >= 0x10000) && (codePoint <= 0x10FFFF));
    }

    /**
     * Describe the first character of the text that is not allowed in XML, or return null if all are allowed.
     */
    public static String getTextError(String text) {
        // A loop rather than a stream, as this is called for every text and attribute of a written document
        int index = 0;
        int length = (text == null) ? 0 : text.length();
        while (index < length) {
            int codePoint = text.codePointAt(index);
            if (!isValidCodePoint(codePoint)) {
                return String.format("Character U+%04X is not allowed in text", codePoint);
            }
            index += Character.charCount(codePoint);
        }
        return null;
    }

    public static String removeInvalidCharacters(String text) {
        if (getTextError(text) == null) {
            return text;
        }
        return text.codePoints().filter(XmlUtils::isValidCodePoint)
                .collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append)
                .toString();
    }

    /**
     * Remove the characters not allowed in XML from all texts and attributes under the node.
     *
     * @return true if anything was removed
     */
    public static boolean removeInvalidCharactersInTree(Node node) {
        boolean result = false;
        if (node instanceof CharacterData data) {
            String text = data.getData();
            if (getTextError(text) != null) {
                data.setData(removeInvalidCharacters(text));
                result = true;
            }
        }
        NamedNodeMap attributes = node.getAttributes();
        if (attributes != null) {
            for (int i = 0; i < attributes.getLength(); i++) {
                Node attribute = attributes.item(i);
                String value = attribute.getNodeValue();
                if (getTextError(value) != null) {
                    attribute.setNodeValue(removeInvalidCharacters(value));
                    result = true;
                }
            }
        }
        for (Node child = node.getFirstChild(); child != null; child = child.getNextSibling()) {
            result |= removeInvalidCharactersInTree(child);
        }
        return result;
    }

    // The JDK transformer rejects only some of the characters not allowed in XML and writes the others as is,
    // giving a file that cannot be loaded
    private static void checkCharacters(Node node) throws IOException {
        if (node instanceof CharacterData data) {
            checkText(data.getData());
        }
        NamedNodeMap attributes = node.getAttributes();
        if (attributes != null) {
            for (int i = 0; i < attributes.getLength(); i++) {
                checkText(attributes.item(i).getNodeValue());
            }
        }
        for (Node child = node.getFirstChild(); child != null; child = child.getNextSibling()) {
            checkCharacters(child);
        }
    }

    private static void checkText(String text) throws IOException {
        String error = getTextError(text);
        if (error != null) {
            throw new IOException(error);
        }
    }

    // The stream is not closed here as it may be shared (e.g. a zip entry), the caller is responsible for that.
    public static void writeDocument(Document doc, OutputStream os) throws IOException {
        checkCharacters(doc);
        try {
            TransformerFactory tFactory = TransformerFactory.newInstance();
            Transformer transformer = tFactory.newTransformer();
            transformer.setOutputProperty(OutputKeys.INDENT, "yes");
            transformer.setOutputProperty("{http://xml.apache.org/xalan}indent-amount", "2");
            transformer.transform(new DOMSource(doc), new StreamResult(os));
        } catch (TransformerException e) {
            throw new IOException(e.getMessage(), e);
        }
    }

    public static void saveDocument(Document doc, File file) throws IOException {
        File parentDir = file.getAbsoluteFile().getParentFile();
        if (!parentDir.exists() && !parentDir.mkdirs()) {
            throw new IOException("Cannot create parent directory for file " + file.getAbsolutePath());
        }
        // Serialise to memory first, to keep the existing file intact on failure, then write it in place
        // to keep its permissions and links
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        writeDocument(doc, buffer);
        Files.write(file.toPath(), buffer.toByteArray());
    }

    public static List<String> readItems(Element parent) {
        List<Element> itemElements = getChildElements(ITEM_ELEMENT, parent);
        return itemElements.stream()
                .map(Node::getTextContent)
                .collect(Collectors.toList());
    }

    public static void writeItems(Collection<String> items, Element parent) {
        items.forEach(item -> createChildElement(ITEM_ELEMENT, parent).setTextContent(item));
    }

    public static List<List<String>> readItemLists(Element parent) {
        List<Element> listElements = getChildElements(LIST_ELEMENT, parent);
        return listElements.stream()
                .map(XmlUtils::readItems)
                .collect(Collectors.toList());
    }

    public static void writeItemLists(Collection<? extends Collection<String>> listOfItems, Element parent) {
        listOfItems.forEach(list -> writeItems(list, createChildElement(LIST_ELEMENT, parent)));
    }

    public static Pair<String, String> readPair(Element pairElement) {
        return Pair.of(pairElement.getAttribute(FIRST_PAIR_ATTRIBUTE), pairElement.getAttribute(SECOND_PAIR_ATTRIBUTE));
    }

    public static void writePair(Pair<String, String> pair, Element parent) {
        Element pairElement = createChildElement(PAIR_ELEMENT, parent);
        pairElement.setAttribute(FIRST_PAIR_ATTRIBUTE, pair.getFirst());
        pairElement.setAttribute(SECOND_PAIR_ATTRIBUTE, pair.getSecond());
    }

    public static List<Pair<String, String>> readPairs(Element parent) {
        List<Element> listElements = getChildElements(PAIR_ELEMENT, parent);
        return listElements.stream()
                .map(XmlUtils::readPair)
                .collect(Collectors.toList());
    }

    public static void writePairs(Collection<? extends Pair<String, String>> listOfPairs, Element parent) {
        listOfPairs.forEach(pair -> writePair(pair, parent));
    }

}
