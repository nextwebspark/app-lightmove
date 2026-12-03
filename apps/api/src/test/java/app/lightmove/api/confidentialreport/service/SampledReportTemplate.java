package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.core.docx.service.DocxPackage;
import app.lightmove.api.core.docx.service.DocxXml;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * An invented firm's template that shows several examples of each repeated block, its own consultant's contact block
 * and a sample sentence: d.t1.r1–r3 three example employers (d.p2–d.p7), d.p9–d.p12 two example schools, d.p14–d.p16
 * the contact block, d.p17 the sample sentence, d.p18 plain text, d.p19 a footer line naming the sample consultant,
 * d.t2 a heading row (d.p20) over two example schools (d.p21–d.p24), d.t3 one row whose cell lists two example
 * bullets after its label (d.p25–d.p27), d.p28 a heading over an empty line, d.p30 a sample date, d.p31 and d.p33 two
 * layouts joined by "or" (d.p32), d.t4 a value's row (d.p34) over an example's own row (d.p35), d.p36 a year over an
 * example bullet (d.p37). Nobody in it exists.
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
                + p("Prepared for the client.")
                + p("Jane Doe · Page 1")
                + table(row(p("EDUCATION")), row(p("2020"), p("School Name")), row(p("2019"), p("School Name")))
                + table(row(p("Key Achievements:") + p("Xxx;") + p("Xxx.")))
                + heading("ASSESSMENT") + p("")
                + p("xx.xx.2026")
                + p("Course: xxx") + p("or") + p("Course list: xxx")
                + table(row(p("Hobby: xxx")), row(p("xxx")))
                + p("2021 – present") + bullet("Key achievement");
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

    private static String bullet(String text) {
        return "<w:p><w:pPr><w:numPr><w:ilvl w:val=\"0\"/><w:numId w:val=\"1\"/></w:numPr></w:pPr><w:r><w:t>"
                + text + "</w:t></w:r></w:p>";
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
