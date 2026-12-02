package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.core.docx.service.DocxPackage;
import app.lightmove.api.core.docx.service.DocxXml;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * An invented firm's template that shows several examples of each repeated block, its own consultant's contact block
 * and a sample sentence: d.t1.r1–r3 three example employers (d.p2–d.p7), d.p9–d.p12 two example schools, d.p14–d.p16
 * the contact block, d.p17 the sample sentence, d.p18 plain text. Nobody in it exists.
 */
final class SampledReportTemplate {

    private SampledReportTemplate() {
    }

    static byte[] docx() {
        String body = heading("CAREER")
                + table(row(p("2018 – present"), p("Company Name")), row(p("2015 – 2018"), p("Company Name")),
                        row(p("2010 – 2015"), p("Company Name")))
                + heading("EDUCATION")
                + p("University: xxx") + p("Degree: xxx") + p("University: xxx") + p("Degree: xxx")
                + heading("CONTACT")
                + p("Jane Doe") + p("jane.doe@firm.example") + p("+44 20 7946 0000")
                + p("A summary of Name of Candidate for Company Name.")
                + p("Prepared for the client.");
        Map<String, byte[]> parts = new LinkedHashMap<>();
        parts.put(DocxPackage.CONTENT_TYPES, utf8("<?xml version=\"1.0\" encoding=\"UTF-8\"?><Types xmlns=\"http://"
                + "schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\""
                + "application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType="
                + "\"application/xml\"/><Override PartName=\"/word/document.xml\" ContentType=\"application/vnd."
                + "openxmlformats-officedocument.wordprocessingml.document.main+xml\"/></Types>"));
        parts.put("_rels/.rels", utf8("<?xml version=\"1.0\" encoding=\"UTF-8\"?><Relationships xmlns=\"http://"
                + "schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://"
                + "schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"word/"
                + "document.xml\"/></Relationships>"));
        parts.put(DocxPackage.DOCUMENT, utf8("<?xml version=\"1.0\" encoding=\"UTF-8\"?><w:document xmlns:w=\""
                + DocxXml.W + "\"><w:body>" + body + "<w:sectPr/></w:body></w:document>"));
        return DocxPackage.of(parts).write();
    }

    private static String heading(String text) {
        return "<w:p><w:pPr><w:pStyle w:val=\"Heading1\"/></w:pPr><w:r><w:t>" + text + "</w:t></w:r></w:p>";
    }

    private static String p(String text) {
        return "<w:p><w:r><w:t xml:space=\"preserve\">" + text + "</w:t></w:r></w:p>";
    }

    private static String row(String... cells) {
        StringBuilder row = new StringBuilder("<w:tr>");
        for (String cell : cells) {
            row.append("<w:tc>").append(cell).append("</w:tc>");
        }
        return row.append("</w:tr>").toString();
    }

    private static String table(String... rows) {
        return "<w:tbl><w:tblPr/><w:tblGrid/>" + String.join("", rows) + "</w:tbl>";
    }

    private static byte[] utf8(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }
}
