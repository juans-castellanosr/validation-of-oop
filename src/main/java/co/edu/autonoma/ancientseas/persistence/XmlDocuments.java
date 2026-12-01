package co.edu.autonoma.ancientseas.persistence;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.stream.XMLOutputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamWriter;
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
     * It streams the tree with StAX instead of running an identity {@code Transformer}: the transformer loads
     * the whole XSLT stack (about 190 classes against about 20), which in the browser runtime made the first
     * save of a session take several seconds.
     */
    static byte[] toBytes(Document document) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            out.write(DECLARATION.getBytes(StandardCharsets.UTF_8));
            XMLStreamWriter writer = XMLOutputFactory.newFactory().createXMLStreamWriter(out, "UTF-8");
            writeElement(writer, document.getDocumentElement(), 0);
            writer.writeCharacters("\n");
            writer.writeEndDocument();
            writer.close();
        } catch (XMLStreamException e) {
            throw new IOException("Cannot serialize XML document", e);
        }
        return out.toByteArray();
    }

    private static void writeElement(XMLStreamWriter writer, Element element, int depth) throws XMLStreamException {
        writer.writeCharacters("\n" + INDENT.repeat(depth));
        List<Element> children = childElements(element);
        String text = element.getTextContent();
        boolean empty = children.isEmpty() && text.isEmpty();
        if (empty) {
            writer.writeEmptyElement(element.getTagName());
        } else {
            writer.writeStartElement(element.getTagName());
        }
        NamedNodeMap attributes = element.getAttributes();
        for (int i = 0; i < attributes.getLength(); i++) {
            Node attribute = attributes.item(i);
            writer.writeAttribute(attribute.getNodeName(), attribute.getNodeValue());
        }
        if (empty) {
            return;
        }
        if (children.isEmpty()) {
            writer.writeCharacters(text);
        } else {
            for (Element child : children) {
                writeElement(writer, child, depth + 1);
            }
            writer.writeCharacters("\n" + INDENT.repeat(depth));
        }
        writer.writeEndElement();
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
