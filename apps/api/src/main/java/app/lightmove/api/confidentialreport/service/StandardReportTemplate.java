package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.confidentialreport.constant.ReportAccent;
import app.lightmove.api.confidentialreport.constant.ReportLabel;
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
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

/**
 * The Standard template every workspace has: a tagged Word file kept as its XML parts under
 * {@code resources/confidentialreport/standard}, so a change to it reads as a diff. Everything drawn in the accent
 * colour — headings' numbers, rules, bullets, the consultant's bar — is drawn in {@link ReportAccent#DEFAULT} there and
 * recoloured here; the template uses that value for nothing else. Its labels are reworded here too, a run at a time,
 * when Platform → Wording has edited them.
 */
@Component
@RequiredArgsConstructor
public class StandardReportTemplate {

    private static final String ROOT = "confidentialreport/standard/";
    private static final List<String> PARTS = List.of(DocxPackage.CONTENT_TYPES, "_rels/.rels",
            DocxPackage.CORE_PROPERTIES, DocxPackage.APP_PROPERTIES, DocxPackage.DOCUMENT, "word/_rels/document.xml.rels",
            "word/styles.xml", "word/numbering.xml", "word/settings.xml", "word/fontTable.xml", "word/header1.xml",
            "word/_rels/header1.xml.rels", "word/header2.xml", "word/_rels/header2.xml.rels", "word/footer1.xml",
            "word/footer2.xml", "word/media/placeholder.png");
    private static final Pattern RECOLOURED_PART = Pattern.compile("word/(document|styles|numbering|header\\d|footer\\d)\\.xml");
    private static final String CREDIT_LINE_TAG = "{{#report.creditLine}}";
    /** A run's section tags around its words: {@code {{#details}}Candidate details}. */
    private static final Pattern RUN = Pattern.compile(
            "((?:\\{\\{[#^/][^{}]*}})*)(\\s*)(.*?)(\\s*)((?:\\{\\{/[^{}]*}})*)", Pattern.DOTALL);
    private static final Map<String, String> TAG_OF_PLACEHOLDER = Map.of(
            "{positionTitle}", "{{position.title}}", "{candidateName}", "{{candidate.name}}");

    private static final Map<String, byte[]> SOURCE = load();

    private final ReportLabels labels;

    /** The template drawn in {@code accentColour}, a {@code #RRGGBB}, in the labels as they read now. */
    public byte[] branded(String accentColour) {
        return reworded(recoloured(accentColour)).write();
    }

    /** The template as it ships, in the default accent: its tags are what a tagged upload is checked against. */
    public byte[] shipped() {
        return recoloured(ReportAccent.DEFAULT).write();
    }

    /**
     * The tagged template an admin makes their own in Word and uploads: the same layout in their accent, without the
     * "Prepared with Uncava" line, which only Standard carries.
     */
    public byte[] startingPoint(String accentColour) {
        DocxPackage docx = reworded(recoloured(accentColour));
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

    /** Unedited, the template is returned as it is, byte for byte; an edited label replaces every run it is. */
    private DocxPackage reworded(DocxPackage docx) {
        Map<String, String> edited = new LinkedHashMap<>();
        for (ReportLabel label : ReportLabel.values()) {
            String served = labels.template(label);
            if (label.inStandardTemplate() && !served.equals(label.shippedText())) {
                edited.put(runOf(label.shippedText()), runOf(served));
            }
        }
        if (edited.isEmpty()) {
            return docx;
        }
        for (String part : docx.templatedParts()) {
            Document document = docx.xml(part).orElseThrow();
            boolean changed = false;
            for (Element text : DocxXml.descendants(document.getDocumentElement(), DocxXml.W, "t")) {
                Matcher run = RUN.matcher(text.getTextContent());
                if (run.matches() && edited.containsKey(run.group(3))) {
                    text.setTextContent(run.group(1) + run.group(2) + edited.get(run.group(3)) + run.group(4)
                            + run.group(5));
                    text.setAttributeNS(DocxXml.XML_NS, "xml:space", "preserve");
                    changed = true;
                }
            }
            if (changed) {
                docx.putXml(part, document);
            }
        }
        return docx;
    }

    /** A label as the template's run spells it: its placeholders are the tags the report fills. */
    static String runOf(String label) {
        String run = label;
        for (Map.Entry<String, String> placeholder : TAG_OF_PLACEHOLDER.entrySet()) {
            run = run.replace(placeholder.getKey(), placeholder.getValue());
        }
        return run;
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
