package app.lightmove.api.core.docx.service;

import app.lightmove.api.core.docx.model.TemplateImage;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

/** Builds small Word templates from WordprocessingML snippets, and reads a rendered one back as paragraphs of text. */
final class TestDocx {

    static final String NAMESPACES = "xmlns:w=\"" + DocxXml.W + "\" xmlns:r=\"" + DocxXml.R + "\" xmlns:wp=\""
            + DocxXml.WP + "\" xmlns:a=\"" + DocxXml.A + "\" xmlns:pic=\"http://schemas.openxmlformats.org/drawingml/2006/picture\""
            + " xmlns:w14=\"" + DocxXml.W14 + "\"";

    private TestDocx() {
    }

    static byte[] withBody(String body) {
        return with(body, null);
    }

    static byte[] with(String body, String header) {
        Map<String, byte[]> parts = new LinkedHashMap<>();
        parts.put(DocxPackage.CONTENT_TYPES, utf8("""
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
                <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
                <Default Extension="xml" ContentType="application/xml"/>
                <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
                </Types>"""));
        parts.put("_rels/.rels", utf8("""
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
                </Relationships>"""));
        parts.put(DocxPackage.DOCUMENT, utf8("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><w:document "
                + NAMESPACES + "><w:body>" + body + "<w:sectPr/></w:body></w:document>"));
        if (header != null) {
            parts.put("word/header1.xml", utf8("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><w:hdr "
                    + NAMESPACES + ">" + header + "</w:hdr>"));
        }
        parts.put(DocxPackage.CORE_PROPERTIES, utf8("""
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <cp:coreProperties xmlns:cp="http://schemas.openxmlformats.org/package/2006/metadata/core-properties" xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:dcterms="http://purl.org/dc/terms/" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance">
                <dc:title>Board profile of Jane Doe</dc:title><dc:creator>Template Author</dc:creator>
                <cp:keywords>Jane Doe</cp:keywords><cp:lastModifiedBy>Template Author</cp:lastModifiedBy>
                </cp:coreProperties>"""));
        parts.put(DocxPackage.APP_PROPERTIES, utf8("""
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Properties xmlns="http://schemas.openxmlformats.org/officeDocument/2006/extended-properties" xmlns:vt="http://schemas.openxmlformats.org/officeDocument/2006/docPropsVTypes">
                <Company>Template Author's Firm</Company><Manager>Someone</Manager>
                <HLinks><vt:vector size="1" baseType="variant"><vt:variant><vt:lpwstr>mailto:jane@example.com</vt:lpwstr></vt:variant></vt:vector></HLinks>
                </Properties>"""));
        return DocxPackage.of(parts).write();
    }

    static String p(String text) {
        return "<w:p><w:r><w:t xml:space=\"preserve\">" + text + "</w:t></w:r></w:p>";
    }

    /** A paragraph whose text is split over runs as Word splits it, the first run bold. */
    static String splitParagraph(String... pieces) {
        StringBuilder runs = new StringBuilder("<w:p>");
        for (int i = 0; i < pieces.length; i++) {
            runs.append("<w:r>").append(i == 0 ? "<w:rPr><w:b/></w:rPr>" : "")
                    .append("<w:t xml:space=\"preserve\">").append(pieces[i]).append("</w:t></w:r>");
        }
        return runs.append("</w:p>").toString();
    }

    static String row(String... cells) {
        StringBuilder row = new StringBuilder("<w:tr>");
        for (String cell : cells) {
            row.append("<w:tc>").append(cell).append("</w:tc>");
        }
        return row.append("</w:tr>").toString();
    }

    static String table(String... rows) {
        return "<w:tbl><w:tblPr/><w:tblGrid><w:gridCol/><w:gridCol/></w:tblGrid>" + String.join("", rows) + "</w:tbl>";
    }

    /** A paragraph holding {@code text} and a 2 × 1 inch picture with an SVG copy and a crop. */
    static String pictureParagraph(String text) {
        return "<w:p><w:r><w:t xml:space=\"preserve\">" + text + "</w:t></w:r><w:r><w:drawing><wp:inline>"
                + "<wp:extent cx=\"1828800\" cy=\"914400\"/><wp:docPr id=\"7\" name=\"Logo\"/><a:graphic><a:graphicData>"
                + "<pic:pic><pic:blipFill><a:blip r:embed=\"rIdOld\"><a:extLst><a:ext uri=\"svg\"/></a:extLst></a:blip>"
                + "<a:srcRect r=\"40000\"/></pic:blipFill><pic:spPr><a:xfrm><a:off x=\"0\" y=\"0\"/>"
                + "<a:ext cx=\"1828800\" cy=\"914400\"/></a:xfrm></pic:spPr></pic:pic></a:graphicData></a:graphic>"
                + "</wp:inline></w:drawing></w:r></w:p>";
    }

    static TemplateImage pngOf(int width, int height) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(Color.ORANGE);
        graphics.fillRect(0, 0, width, height);
        graphics.dispose();
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(image, "png", out);
            return new TemplateImage(out.toByteArray(), "image/png", width, height);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    /** Each top-level paragraph of the part's body — tables' paragraphs included, in order — as its text. */
    static List<String> paragraphs(byte[] docx, String partName) {
        Document part = DocxPackage.read(docx).xml(partName).orElseThrow();
        List<String> texts = new ArrayList<>();
        for (Element paragraph : DocxXml.descendants(part.getDocumentElement(), DocxXml.W, "p")) {
            texts.add(new ParagraphText(paragraph).text());
        }
        return texts;
    }

    static List<String> paragraphs(byte[] docx) {
        return paragraphs(docx, DocxPackage.DOCUMENT);
    }

    static Document part(byte[] docx, String partName) {
        return DocxPackage.read(docx).xml(partName).orElseThrow();
    }

    private static byte[] utf8(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }
}
