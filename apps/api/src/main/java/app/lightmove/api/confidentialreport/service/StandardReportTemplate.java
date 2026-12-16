package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.confidentialreport.constant.ReportAccent;
import app.lightmove.api.core.docx.service.DocxPackage;
import app.lightmove.api.core.docx.service.DocxXml;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

/**
 * The Standard template every workspace has: a tagged Word file kept as its XML parts under
 * {@code resources/confidentialreport/standard}, so a change to it reads as a diff. Everything drawn in the accent
 * colour — headings' numbers, rules, bullets, the consultant's bar — is drawn in {@link ReportAccent#DEFAULT} there and
 * recoloured here; the template uses that value for nothing else.
 */
@Component
public class StandardReportTemplate {

    private static final String ROOT = "confidentialreport/standard/";
    private static final List<String> PARTS = List.of(DocxPackage.CONTENT_TYPES, "_rels/.rels",
            DocxPackage.CORE_PROPERTIES, DocxPackage.APP_PROPERTIES, DocxPackage.DOCUMENT, "word/_rels/document.xml.rels",
            "word/styles.xml", "word/numbering.xml", "word/settings.xml", "word/fontTable.xml", "word/header1.xml",
            "word/_rels/header1.xml.rels", "word/header2.xml", "word/_rels/header2.xml.rels", "word/footer1.xml",
            "word/footer2.xml", "word/media/placeholder.png");
    private static final Pattern RECOLOURED_PART = Pattern.compile("word/(document|styles|numbering|header\\d|footer\\d)\\.xml");
    private static final String CREDIT_LINE_TAG = "{{#report.creditLine}}";

    private static final Map<String, byte[]> SOURCE = load();

    /** The template drawn in {@code accentColour}, a {@code #RRGGBB}. */
    public byte[] branded(String accentColour) {
        return recoloured(accentColour).write();
    }

    /**
     * The tagged template an admin makes their own in Word and uploads: the same layout in their accent, without the
     * "Prepared with Uncava" line, which only Standard carries.
     */
    public byte[] startingPoint(String accentColour) {
        DocxPackage docx = recoloured(accentColour);
        Document document = docx.xml(DocxPackage.DOCUMENT).orElseThrow();
        for (Element paragraph : DocxXml.descendants(document.getDocumentElement(), DocxXml.W, "p")) {
            if (textOf(paragraph).contains(CREDIT_LINE_TAG)) {
                paragraph.getParentNode().removeChild(paragraph);
            }
        }
        docx.putXml(DocxPackage.DOCUMENT, document);
        return docx.write();
    }

    private static DocxPackage recoloured(String accentColour) {
        if (!ReportAccent.FORMAT.matcher(accentColour).matches()) {
            throw new IllegalArgumentException("an accent colour is #RRGGBB, not " + accentColour);
        }
        String from = "\"" + ReportAccent.DEFAULT.substring(1) + "\"";
        String to = "\"" + accentColour.substring(1) + "\"";
        Map<String, byte[]> parts = new LinkedHashMap<>();
        SOURCE.forEach((name, content) -> parts.put(name, RECOLOURED_PART.matcher(name).matches()
                ? new String(content, StandardCharsets.UTF_8).replace(from, to).getBytes(StandardCharsets.UTF_8)
                : content));
        return DocxPackage.of(parts);
    }

    private static String textOf(Element paragraph) {
        StringBuilder text = new StringBuilder();
        for (Element node : DocxXml.descendants(paragraph, DocxXml.W, "t")) {
            text.append(node.getTextContent());
        }
        return text.toString();
    }

    private static Map<String, byte[]> load() {
        Map<String, byte[]> parts = new LinkedHashMap<>();
        for (String name : PARTS) {
            try (InputStream content = new ClassPathResource(ROOT + name).getInputStream()) {
                parts.put(name, content.readAllBytes());
            } catch (IOException missing) {
                throw new UncheckedIOException("the Standard report template has no " + name, missing);
            }
        }
        return Collections.unmodifiableMap(parts);
    }
}
