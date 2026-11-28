package app.lightmove.api.core.docx.service;

import app.lightmove.api.core.docx.model.DocxProperties;
import app.lightmove.api.core.docx.model.DocxRendering;
import app.lightmove.api.core.docx.model.TemplateFields;
import java.time.Clock;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicLong;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

/**
 * Fills a Word template's {@code {{…}}} tags — in its body, headers, footers and text boxes — from {@link TemplateFields},
 * and rewrites its properties. Works on the package's own XML, so whatever the template draws that no tag touches
 * (styles, numbering, shapes, fields such as page numbers) comes through as it was. The tags are
 * {@code {{path}}}, {@code {{#path}}…{{/path}}}, {@code {{^path}}…{{/path}}} and {@code {{@path}}}
 * ({@link app.lightmove.api.core.docx.constant.TemplateTagKind}); where a section spans is {@link TemplatePartRenderer}'s.
 */
@Service
@RequiredArgsConstructor
public class DocxTemplateRenderer {

    private final Clock clock;

    public DocxRendering render(byte[] template, TemplateFields values, DocxProperties properties) {
        DocxPackage docx = DocxPackage.read(template);
        DocxImages images = new DocxImages(docx);
        Set<String> unresolved = new TreeSet<>();
        AtomicLong drawingIds = new AtomicLong();
        for (String partName : docx.templatedParts()) {
            Document part = docx.xml(partName).orElseThrow();
            Element container = DocxPackage.DOCUMENT.equals(partName)
                    ? DocxXml.children(part.getDocumentElement(), DocxXml.W, "body").getFirst()
                    : part.getDocumentElement();
            new TemplatePartRenderer(partName, images, unresolved).render(container, TemplateScope.root(values));
            numberDrawings(part.getDocumentElement(), drawingIds);
            docx.putXml(partName, part);
        }
        images.finish();
        DocxPropertiesWriter.write(docx, properties, clock);
        return new DocxRendering(docx.write(), unresolved);
    }

    /** Word refuses a file whose drawings share an id, and every repeated row or paragraph copied one. */
    private static void numberDrawings(Element root, AtomicLong drawingIds) {
        for (Element drawing : DocxXml.descendants(root, DocxXml.WP, "docPr")) {
            drawing.setAttribute("id", Long.toString(drawingIds.incrementAndGet()));
        }
    }
}
