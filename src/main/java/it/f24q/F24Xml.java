package it.f24q;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.stream.XMLOutputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamWriter;
import javax.xml.validation.Schema;
import javax.xml.validation.SchemaFactory;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Set;
import java.util.Base64;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

final class F24Xml implements FormatAdapter {
    static final String NAMESPACE = "urn:f24q:documento:1";
    private static final FormatSpec SPEC = new FormatSpec("xml", "F24Q v1", "locally-validated",
            "not-applicable", "import/export", "XML nativo F24Q", 128 * 1024);
    private static final Set<String> OBJECTS = Set.of("contribuente", "coobbligato", "indirizzi",
            "domicilioFiscale", "sedeLegale", "residenza", "contatti", "provenienza");
    private static final Schema SCHEMA = schema();

    private static Schema schema() {
        try {
            var factory = SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setProperty(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            return factory.newSchema(F24Xml.class.getResource("schema/f24q-v1.xsd"));
        } catch (SAXException error) {
            throw new ExceptionInInitializerError(error);
        }
    }

    @Override public FormatSpec spec() { return SPEC; }

    @Override public boolean recognizes(byte[] input) {
        if (input.length > SPEC.maxBytes()) return false;
        int start = 0;
        if (input.length >= 3 && input[0] == (byte) 0xef && input[1] == (byte) 0xbb && input[2] == (byte) 0xbf) {
            start = 3;
        }
        while (start < input.length && (input[start] == ' ' || input[start] == '\t'
                || input[start] == '\n' || input[start] == '\r')) start++;
        return start < input.length && input[start] == '<';
    }

    @Override public Conversion read(byte[] bytes) throws IOException {
        if (bytes.length > SPEC.maxBytes()) throw Telematic.error("INPUT_LIMIT", "xml", "XML oltre il limite");
        try {
            var factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            factory.setAttribute("jdk.xml.maxElementDepth", 8);
            factory.setSchema(SCHEMA);
            var builder = factory.newDocumentBuilder();
            builder.setErrorHandler(new DefaultHandler() {
                @Override public void error(org.xml.sax.SAXParseException error) throws SAXException { throw error; }
                @Override public void fatalError(org.xml.sax.SAXParseException error) throws SAXException { throw error; }
            });
            var root = builder.parse(new ByteArrayInputStream(bytes)).getDocumentElement();
            if (!"f24q".equals(root.getLocalName()) || !NAMESPACE.equals(root.getNamespaceURI())) {
                throw Telematic.error("INVALID_XML", "xml", "Radice o namespace F24Q non riconosciuto");
            }
            var data = object(root);
            Payload.validate(data);
            return Conversion.single(data);
        } catch (SAXException | ParserConfigurationException | NumberFormatException error) {
            throw Telematic.error("INVALID_XML", "xml", "XML non conforme allo schema F24Q v1");
        }
    }

    private static ObjectNode object(Element parent) throws IOException {
        var result = Telematic.obj();
        for (Node child = parent.getFirstChild(); child != null; child = child.getNextSibling()) {
            if (!(child instanceof Element element)) continue;
            String name = element.getLocalName();
            if (name.equals("righe")) {
                var rows = result.putArray(name);
                for (Node row = element.getFirstChild(); row != null; row = row.getNextSibling()) {
                    if (row instanceof Element record) rows.add(object(record));
                }
            } else if (OBJECTS.contains(name)) {
                result.set(name, object(element));
            } else {
                String value = element.getTextContent();
                if (name.endsWith("Centesimi") || name.equals("numeroImmobili") || name.equals("schemaVersion")) {
                    result.put(name, Long.parseLong(value.strip().replaceFirst("^([+-]?)0+(?=[0-9])", "$1")));
                } else if (Telematic.FLAGS.contains(name)) {
                    result.put(name, Set.of("1", "true").contains(value.strip()));
                } else {
                    if (element.hasAttribute("encoding")) {
                        try {
                            value = StandardCharsets.UTF_8.newDecoder().decode(
                                    ByteBuffer.wrap(Base64.getDecoder().decode(value))).toString();
                        } catch (IllegalArgumentException | java.nio.charset.CharacterCodingException error) {
                            throw Telematic.error("INVALID_XML", name, "Testo Base64 UTF-8 non valido");
                        }
                    }
                    result.put(name, value);
                }
            }
        }
        return result;
    }

    @Override public byte[] write(Conversion data) throws IOException {
        validate(data);
        var out = new ByteArrayOutputStream();
        try {
            var writer = XMLOutputFactory.newFactory().createXMLStreamWriter(out, "UTF-8");
            writer.writeStartDocument("UTF-8", "1.0");
            writer.writeStartElement("f24q");
            writer.writeDefaultNamespace(NAMESPACE);
            children(writer, Payload.sorted(data.single()));
            writer.writeEndElement();
            writer.writeEndDocument();
            writer.close();
        } catch (XMLStreamException error) {
            throw new IOException("Scrittura XML F24Q fallita", error);
        }
        return out.toByteArray();
    }

    private static void children(XMLStreamWriter writer, JsonNode value) throws XMLStreamException {
        for (var entry : value.properties()) {
            writer.writeStartElement(entry.getKey());
            var child = entry.getValue();
            if (child.isArray()) {
                for (JsonNode row : child) {
                    writer.writeStartElement("riga");
                    children(writer, row);
                    writer.writeEndElement();
                }
            } else if (child.isObject()) {
                children(writer, child);
            } else {
                String text = child.asText();
                if (text.indexOf(0xfffe) >= 0 || text.indexOf(0xffff) >= 0) {
                    writer.writeAttribute("encoding", "base64");
                    text = Base64.getEncoder().encodeToString(text.getBytes(StandardCharsets.UTF_8));
                }
                writer.writeCharacters(text);
            }
            writer.writeEndElement();
        }
    }
}
