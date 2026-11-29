package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.core.docx.service.DocxPackage;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A one-page report template an invented firm might upload, for the template map's Try it: a details table with
 * example values, a career table with one example employer, a guidance passage, a hobbies line and a five-level rating
 * table marked with crosses. Nobody in it exists.
 */
public final class FictionalReportTemplate {

    private static final String W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";

    private FictionalReportTemplate() {
    }

    public static byte[] docx() {
        String body = heading("CANDIDATE REPORT")
                + table(row(p("Name:"), p("Firstname Lastname")), row(p("Born:"), p("19xx")),
                        row(p("Location:"), p("City, Country")), row(p("Notice period:"), p("x months")),
                        row(p("Current package:"), p("xxx.xxx,00")))
                + heading("CAREER")
                + table(row(p("2018 – present"), p("Company name")), row(p(""), p("Job title")),
                        row(p(""), bullet("Achievement one")), row(p(""), bullet("Achievement two")))
                + heading("MOTIVATION")
                + p("Short information about why the candidate is interested in this role and what would make them"
                        + " move.")
                + p("Hobbies: xxx")
                + heading("COMPETENCIES")
                + table(row(p("Competency"), p("Low"), p(""), p(""), p(""), p("High")),
                        row(p("Strategic thinking"), p(""), p(""), p("X"), p(""), p("")),
                        row(p("Leadership"), p(""), p(""), p(""), p("X"), p("")),
                        row(p("Communication"), p(""), p("X"), p(""), p(""), p("")));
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
        parts.put(DocxPackage.DOCUMENT, utf8("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<w:document xmlns:w=\"" + W + "\"><w:body>" + body + "<w:sectPr/></w:body></w:document>"));
        return DocxPackage.of(parts).write();
    }

    private static String heading(String text) {
        return "<w:p><w:pPr><w:pStyle w:val=\"Heading1\"/></w:pPr><w:r><w:t>" + text + "</w:t></w:r></w:p>";
    }

    private static String p(String text) {
        return "<w:p><w:r><w:t xml:space=\"preserve\">" + text + "</w:t></w:r></w:p>";
    }

    private static String bullet(String text) {
        return "<w:p><w:pPr><w:numPr><w:ilvl w:val=\"0\"/><w:numId w:val=\"1\"/></w:numPr></w:pPr><w:r><w:t>" + text
                + "</w:t></w:r></w:p>";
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
