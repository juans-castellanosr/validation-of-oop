package co.edu.autonoma.ancientseas.persistence;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;

final class XmlDocuments {

    private static final String INDENT = "  ";
    private static final String DECLARATION = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"no\"?>";

    private XmlDocuments() {
    }

    static Document create() {
        return newBuilder().newDocument();
    }

    static Document parse(InputStream in) throws SAXException, IOException {
        return newBuilder().parse(in);
    }

    /**
     * Writes a document built by this application (elements, attributes and text only) as indented UTF-8 XML.
     * It serializes the tree directly instead of running an identity {@code Transformer}: the transformer loads
     * the whole XSLT stack (about 190 classes), which in the browser runtime made the first save of a session
     * take several seconds. Characters that an XML reader would normalize are written as character references,
     * as the transformer did, so every value reads back exactly as it was written.
     */
    static byte[] toBytes(Document document) {
        StringBuilder xml = new StringBuilder(DECLARATION);
        writeElement(xml, document.getDocumentElement(), 0);
        return xml.append('\n').toString().getBytes(StandardCharsets.UTF_8);
    }

    private static void writeElement(StringBuilder xml, Element element, int depth) {
        xml.append('\n').append(INDENT.repeat(depth)).append('<').append(element.getTagName());
        NamedNodeMap attributes = element.getAttributes();
        for (int i = 0; i < attributes.getLength(); i++) {
            Node attribute = attributes.item(i);
            xml.append(' ').append(attribute.getNodeName()).append("=\"");
            escape(xml, attribute.getNodeValue(), true);
            xml.append('"');
        }
        List<Element> children = childElements(element);
        String text = element.getTextContent();
        if (children.isEmpty() && text.isEmpty()) {
            xml.append("/>");
            return;
        }
        xml.append('>');
        if (children.isEmpty()) {
            escape(xml, text, false);
        } else {
            for (Element child : children) {
                writeElement(xml, child, depth + 1);
            }
            xml.append('\n').append(INDENT.repeat(depth));
        }
        xml.append("</").append(element.getTagName()).append('>');
    }

    /**
     * Appends a value with the markup characters escaped. In attributes, readers turn tabs and line breaks into
     * spaces, and in text they turn carriage returns into line feeds, so those are written as references.
     */
    private static void escape(StringBuilder xml, String value, boolean attribute) {
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '&' -> xml.append("&amp;");
                case '<' -> xml.append("&lt;");
                case '>' -> xml.append("&gt;");
                case '"' -> xml.append(attribute ? "&quot;" : "\"");
                case '\t' -> xml.append(attribute ? "&#9;" : "\t");
                case '\n' -> xml.append(attribute ? "&#10;" : "\n");
                case '\r' -> xml.append("&#13;");
                default -> xml.append(c);
            }
        }
    }

    private static List<Element> childElements(Element element) {
        List<Element> children = new ArrayList<>();
        NodeList nodes = element.getChildNodes();
        for (int i = 0; i < nodes.getLength(); i++) {
            if (nodes.item(i) instanceof Element child) {
                children.add(child);
            }
        }
        return children;
    }

    private static DocumentBuilder newBuilder() {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            DocumentBuilder builder = factory.newDocumentBuilder();
            builder.setErrorHandler(new DefaultHandler());
            return builder;
        } catch (ParserConfigurationException e) {
            throw new IllegalStateException("XML parser lacks a required security feature", e);
        }
    }
}
