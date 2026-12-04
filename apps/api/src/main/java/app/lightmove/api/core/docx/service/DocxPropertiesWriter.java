package app.lightmove.api.core.docx.service;

import app.lightmove.api.core.docx.model.DocxProperties;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

/**
 * Rewrites what a document says about itself. A template's own properties are its author's — and an earlier report's
 * keywords or hyperlink list can carry a candidate's name, address or profile link — so each is replaced or dropped.
 */
final class DocxPropertiesWriter {

    private static final String CORE = "http://schemas.openxmlformats.org/package/2006/metadata/core-properties";
    private static final String DC = "http://purl.org/dc/elements/1.1/";
    private static final String DC_TERMS = "http://purl.org/dc/terms/";
    private static final String XSI = "http://www.w3.org/2001/XMLSchema-instance";
    private static final String EXTENDED = "http://schemas.openxmlformats.org/officeDocument/2006/extended-properties";

    /** What a template's app.xml can hold of its author or an earlier document: the manager, hyperlinks, part titles. */
    private static final List<String> APP_LEFTOVERS = List.of("Manager", "HLinks", "HeadingPairs", "TitlesOfParts",
            "HyperlinkBase");

    private DocxPropertiesWriter() {
    }

    static void write(DocxPackage docx, DocxProperties properties, Clock clock) {
        docx.xml(DocxPackage.CORE_PROPERTIES).ifPresent(core -> {
            Element root = core.getDocumentElement();
            set(core, root, DC, "dc:title", properties.title());
            set(core, root, DC, "dc:subject", properties.subject());
            set(core, root, DC, "dc:creator", properties.author());
            set(core, root, CORE, "cp:lastModifiedBy", properties.author());
            set(core, root, CORE, "cp:keywords", "");
            set(core, root, DC, "dc:description", "");
            set(core, root, CORE, "cp:category", "");
            set(core, root, CORE, "cp:revision", "1");
            String now = Instant.now(clock).truncatedTo(ChronoUnit.SECONDS).toString();
            setDate(core, root, "dcterms:created", now);
            setDate(core, root, "dcterms:modified", now);
            docx.putXml(DocxPackage.CORE_PROPERTIES, core);
        });
        docx.xml(DocxPackage.APP_PROPERTIES).ifPresent(app -> {
            Element root = app.getDocumentElement();
            for (String name : APP_LEFTOVERS) {
                DocxXml.children(root, EXTENDED, name).forEach(root::removeChild);
            }
            set(app, root, EXTENDED, "Company", properties.company());
            docx.putXml(DocxPackage.APP_PROPERTIES, app);
        });
    }

    private static void set(Document document, Element root, String namespace, String qualifiedName, String value) {
        String localName = qualifiedName.substring(qualifiedName.indexOf(':') + 1);
        Element element = DocxXml.children(root, namespace, localName).stream().findFirst().orElseGet(() -> {
            Element created = document.createElementNS(namespace, qualifiedName);
            root.appendChild(created);
            return created;
        });
        element.setTextContent(value == null ? "" : value);
    }

    private static void setDate(Document document, Element root, String qualifiedName, String value) {
        set(document, root, DC_TERMS, qualifiedName, value);
        Element element = DocxXml.children(root, DC_TERMS, qualifiedName.substring(qualifiedName.indexOf(':') + 1))
                .getFirst();
        element.setAttributeNS(XSI, "xsi:type", "dcterms:W3CDTF");
    }
}
