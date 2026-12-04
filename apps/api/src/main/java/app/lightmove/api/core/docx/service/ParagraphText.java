package app.lightmove.api.core.docx.service;

import app.lightmove.api.core.docx.model.TemplateTag;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

/**
 * A paragraph's own text — its runs, its hyperlinks' runs, not the text boxes inside it — read as one string however
 * Word split it into runs, with a span of it replaced in place. A value takes the formatting of the run its tag starts
 * in; the runs the rest of the tag spanned keep their formatting and lose only their share of its characters.
 */
final class ParagraphText {

    private static final Pattern BRACES = Pattern.compile("\\{\\{([^{}]*)}}");

    private static final Set<String> RUN_MARKS = Set.of("sym", "tab", "br", "cr");

    /**
     * Characters XML 1.0 cannot hold: a CV pasted from a PDF carries form feeds and vertical tabs, and one of them would
     * make the whole file unreadable to Word.
     */
    private static final Pattern NOT_XML = Pattern.compile("[^\\x09\\x0A\\x0D\\x20-\\x{D7FF}\\x{E000}-\\x{FFFD}\\x{10000}-\\x{10FFFF}]");

    private final Element paragraph;

    ParagraphText(Element paragraph) {
        this.paragraph = paragraph;
    }

    String text() {
        StringBuilder text = new StringBuilder();
        for (Element node : textNodes()) {
            text.append(node.getTextContent());
        }
        return text.toString();
    }

    /** Every {{…}} in the text that reads as a tag, in order; braces around anything else are left as text. */
    List<PlacedTag> tags() {
        List<PlacedTag> tags = new ArrayList<>();
        Matcher matcher = BRACES.matcher(text());
        while (matcher.find()) {
            Optional<TemplateTag> tag = TemplateTag.parse(matcher.group(1));
            if (tag.isPresent()) {
                tags.add(new PlacedTag(tag.get(), matcher.start(), matcher.end()));
            }
        }
        return tags;
    }

    /**
     * Replaces {@code [start, end)} with {@code value}; its line breaks become Word line breaks. A symbol, tab or break
     * between the words replaced goes with them: a template's "000 PLN ⇒ 000 EUR" left its arrows after the value.
     */
    void replace(int start, int end, String value) {
        String clean = NOT_XML.matcher(value.replace("\r\n", "\n").replace('\r', '\n').replace('\t', ' ')).replaceAll("");
        int position = 0;
        boolean written = false;
        List<Element> marksWithin = new ArrayList<>();
        for (Element node : ownContent()) {
            if (!DocxXml.is(node, DocxXml.W, "t")) {
                if (start < position && position < end) {
                    marksWithin.add(node);
                }
                continue;
            }
            String content = node.getTextContent();
            int from = Math.max(position, start);
            int to = Math.min(position + content.length(), end);
            if (from < to) {
                String before = content.substring(0, from - position);
                String after = content.substring(to - position);
                if (!written) {
                    writeLines(node, before + clean + after);
                    written = true;
                } else {
                    node.setTextContent(before + after);
                }
                node.setAttributeNS(DocxXml.XML_NS, "xml:space", "preserve");
            }
            position += content.length();
        }
        marksWithin.forEach(mark -> mark.getParentNode().removeChild(mark));
    }

    /** The paragraph's own {@code w:t}, in order: not those of a text box or a nested paragraph inside it. */
    private List<Element> textNodes() {
        List<Element> nodes = new ArrayList<>();
        for (Element node : DocxXml.descendants(paragraph, DocxXml.W, "t")) {
            if (DocxXml.ancestor(node, DocxXml.W, "p", null) == paragraph) {
                nodes.add(node);
            }
        }
        return nodes;
    }

    /** The paragraph's own {@code w:t} and run marks, in order. */
    private List<Element> ownContent() {
        List<Element> nodes = new ArrayList<>();
        for (Element node : DocxXml.descendants(paragraph, DocxXml.W, "*")) {
            boolean text = DocxXml.is(node, DocxXml.W, "t");
            boolean mark = RUN_MARKS.contains(node.getLocalName()) && DocxXml.is(node.getParentNode(), DocxXml.W, "r");
            if ((text || mark) && DocxXml.ancestor(node, DocxXml.W, "p", null) == paragraph) {
                nodes.add(node);
            }
        }
        return nodes;
    }

    private static void writeLines(Element node, String text) {
        String[] lines = text.split("\n", -1);
        node.setTextContent(lines[0]);
        Document document = node.getOwnerDocument();
        Element previous = node;
        for (int i = 1; i < lines.length; i++) {
            Element lineBreak = DocxXml.element(document, DocxXml.W, "w:br");
            Element line = DocxXml.element(document, DocxXml.W, "w:t");
            line.setAttributeNS(DocxXml.XML_NS, "xml:space", "preserve");
            line.setTextContent(lines[i]);
            node.getParentNode().insertBefore(lineBreak, previous.getNextSibling());
            node.getParentNode().insertBefore(line, lineBreak.getNextSibling());
            previous = line;
        }
    }
}
