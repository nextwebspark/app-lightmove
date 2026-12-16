package app.lightmove.api.core.docx.service;

import app.lightmove.api.core.docx.model.OutlineParagraph;
import app.lightmove.api.core.docx.model.OutlineRow;
import app.lightmove.api.core.docx.model.TemplateTag;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

/**
 * A Word file's paragraphs and table rows under ids that stay the same each time it is read, and the edits that tag it.
 * An edit to a text box is made to both its copies ({@code mc:Choice} and {@code mc:Fallback}).
 */
public final class DocxOutline {

    private static final Pattern PART = Pattern.compile("word/(document|header|footer)(\\d*)\\.xml");

    private final DocxPackage docx;
    private final Map<String, Document> parts = new LinkedHashMap<>();
    private final List<OutlineParagraph> paragraphs = new ArrayList<>();
    private final List<OutlineRow> rows = new ArrayList<>();
    private final Map<String, Element> paragraphById = new HashMap<>();
    private final Map<String, Element> rowById = new HashMap<>();
    private final Map<String, Integer> order = new HashMap<>();
    private final Map<Element, Element> fallbackOf = new IdentityHashMap<>();
    private final Map<String, Element> roots = new HashMap<>();

    private DocxOutline(DocxPackage docx) {
        this.docx = docx;
    }

    public static DocxOutline of(DocxPackage docx) {
        DocxOutline outline = new DocxOutline(docx);
        for (String partName : docx.templatedParts()) {
            Matcher name = PART.matcher(partName);
            if (!name.matches()) {
                continue;
            }
            String prefix = switch (name.group(1)) {
                case "document" -> "d";
                case "header" -> "h" + name.group(2);
                default -> "f" + name.group(2);
            };
            Document part = docx.xml(partName).orElseThrow();
            outline.parts.put(partName, part);
            outline.roots.put(prefix, rootOf(partName, part));
            outline.read(prefix, rootOf(partName, part));
        }
        return outline;
    }

    public List<OutlineParagraph> paragraphs() {
        return List.copyOf(paragraphs);
    }

    public List<OutlineRow> rows() {
        return List.copyOf(rows);
    }

    public Optional<OutlineParagraph> paragraph(String id) {
        return paragraphs.stream().filter(paragraph -> paragraph.id().equals(id)).findFirst();
    }

    boolean hasRow(String id) {
        return rowById.containsKey(id);
    }

    /** Where a paragraph comes in the file, across the body, headers and footers; -1 for an id it does not hold. */
    public int positionOf(String paragraphId) {
        return order.getOrDefault(paragraphId, -1);
    }

    /** The paragraphs of a row's own cells, in order: not those of a table nested in one. */
    public List<String> paragraphsOfRow(String rowId) {
        return paragraphs.stream().filter(paragraph -> rowId.equals(paragraph.row())).map(OutlineParagraph::id)
                .toList();
    }

    /** Every tag the file's text holds, in order: a text box's once, from Word's own copy. */
    public List<TemplateTag> tags() {
        return paragraphs.stream()
                .flatMap(paragraph -> new ParagraphText(paragraphById.get(paragraph.id())).tags().stream())
                .map(PlacedTag::tag)
                .toList();
    }

    /** The tags one paragraph's own text holds, in order. */
    public List<TemplateTag> tagsOf(String paragraphId) {
        return new ParagraphText(copiesOf(paragraphId).getFirst()).tags().stream().map(PlacedTag::tag).toList();
    }

    /** {@code exact} in place of the first place the paragraph says it outside a tag, or of its whole text where null. */
    public void replace(String paragraphId, @Nullable String exact, String with) {
        for (Element paragraph : copiesOf(paragraphId)) {
            ParagraphText text = new ParagraphText(paragraph);
            String whole = text.text();
            if (exact == null || exact.isEmpty()) {
                if (whole.isEmpty()) {
                    append(paragraph, with);
                } else {
                    text.replace(0, whole.length(), with);
                }
                continue;
            }
            int at = firstOutsideTags(whole, exact);
            if (at < 0) {
                throw new IllegalArgumentException("paragraph " + paragraphId + " does not say what is to be replaced");
            }
            text.replace(at, at + exact.length(), with);
        }
    }

    /** Where {@code text} first says {@code exact} clear of every {@code {{…}}} in it, or -1. */
    public static int firstOutsideTags(String text, String exact) {
        for (int at = text.indexOf(exact); at >= 0; at = text.indexOf(exact, at + 1)) {
            int opened = text.lastIndexOf("{{", at + exact.length() - 1);
            int closed = opened < 0 ? -1 : text.indexOf("}}", opened);
            if (opened < 0 || closed < 0 || closed + 2 <= at) {
                return at;
            }
        }
        return -1;
    }

    /** Takes the highlighter off the runs holding a tag: a template marks what is to be filled, a report never. */
    public void unhighlightTags(String paragraphId) {
        for (Element paragraph : copiesOf(paragraphId)) {
            ownTexts(paragraph).stream()
                    .filter(text -> text.getTextContent().contains("{{") || text.getTextContent().contains("}}"))
                    .map(text -> (Element) text.getParentNode())
                    .flatMap(run -> DocxXml.children(run, DocxXml.W, "rPr").stream())
                    .flatMap(properties -> DocxXml.children(properties, DocxXml.W, "highlight").stream())
                    .forEach(highlight -> highlight.getParentNode().removeChild(highlight));
        }
    }

    public void prepend(String paragraphId, String text) {
        for (Element paragraph : copiesOf(paragraphId)) {
            List<Element> texts = ownTexts(paragraph);
            if (texts.isEmpty()) {
                append(paragraph, text);
            } else {
                texts.getFirst().setTextContent(text + texts.getFirst().getTextContent());
                texts.getFirst().setAttributeNS(DocxXml.XML_NS, "xml:space", "preserve");
            }
        }
    }

    public void append(String paragraphId, String text) {
        copiesOf(paragraphId).forEach(paragraph -> append(paragraph, text));
    }

    public void removeParagraph(String paragraphId) {
        copiesOf(paragraphId).forEach(paragraph -> paragraph.getParentNode().removeChild(paragraph));
    }

    /**
     * Everything of the part from the block holding {@code fromParagraph} to the one holding {@code toParagraph}: whole
     * paragraphs and tables, so a layout removed takes its tables with it.
     */
    public void removeBlocks(String fromParagraph, String toParagraph) {
        int part = fromParagraph.indexOf('.');
        Element root = part < 0 ? null : roots.get(fromParagraph.substring(0, part));
        if (root == null) {
            throw new IllegalArgumentException("no paragraph " + fromParagraph);
        }
        Element first = blockOf(copiesOf(fromParagraph).getFirst(), root);
        Element last = blockOf(copiesOf(toParagraph).getFirst(), root);
        if (first == null || last == null) {
            throw new IllegalArgumentException("no run " + fromParagraph + " to " + toParagraph);
        }
        List<Element> doomed = new ArrayList<>();
        for (Element block = first; block != null; block = nextElement(block)) {
            doomed.add(block);
            if (block == last) {
                doomed.forEach(gone -> root.removeChild(gone));
                return;
            }
        }
        throw new IllegalArgumentException(toParagraph + " comes before " + fromParagraph);
    }

    /** Whether a row's cells hold a table of their own. */
    public boolean nestsTables(String rowId) {
        Element row = rowById.get(rowId);
        return row != null && !DocxXml.descendants(row, DocxXml.W, "tbl").isEmpty();
    }

    public void removeRow(String rowId) {
        Element row = rowById.get(rowId);
        if (row == null) {
            throw new IllegalArgumentException("no row " + rowId);
        }
        row.getParentNode().removeChild(row);
    }

    /** Puts every edited part back into the package, repaired where an edit left what Word refuses. */
    public void finish() {
        parts.forEach((partName, part) -> {
            DocxStructureRepair.repair(rootOf(partName, part));
            docx.putXml(partName, part);
        });
    }

    private void read(String prefix, Element root) {
        for (Element alternate : DocxXml.descendants(root, DocxXml.MC, "AlternateContent")) {
            List<Element> choice = DocxXml.children(alternate, DocxXml.MC, "Choice");
            List<Element> fallback = DocxXml.children(alternate, DocxXml.MC, "Fallback");
            if (choice.isEmpty() || fallback.isEmpty()) {
                continue;
            }
            List<Element> chosen = DocxXml.descendants(choice.getFirst(), DocxXml.W, "p");
            List<Element> older = DocxXml.descendants(fallback.getFirst(), DocxXml.W, "p");
            if (chosen.size() == older.size()) {
                for (int i = 0; i < chosen.size(); i++) {
                    fallbackOf.put(chosen.get(i), older.get(i));
                }
            }
        }
        Map<Element, String> rowIds = new IdentityHashMap<>();
        int tableNumber = 0;
        for (Element table : DocxXml.descendants(root, DocxXml.W, "tbl")) {
            if (inFallback(table, root)) {
                continue;
            }
            String tableId = prefix + ".t" + ++tableNumber;
            int rowNumber = 0;
            for (Element row : DocxXml.children(table, DocxXml.W, "tr")) {
                String rowId = tableId + ".r" + ++rowNumber;
                rowIds.put(row, rowId);
                rowById.put(rowId, row);
                rows.add(new OutlineRow(rowId, tableId, DocxXml.children(row, DocxXml.W, "tc").size()));
            }
        }
        int paragraphNumber = 0;
        for (Element paragraph : DocxXml.descendants(root, DocxXml.W, "p")) {
            if (inFallback(paragraph, root)) {
                continue;
            }
            String id = prefix + ".p" + ++paragraphNumber;
            Element row = DocxXml.ancestor(paragraph, DocxXml.W, "tr", root);
            Element cell = DocxXml.ancestor(paragraph, DocxXml.W, "tc", root);
            int cellNumber = row == null || cell == null ? 0
                    : DocxXml.children(row, DocxXml.W, "tc").indexOf(cell) + 1;
            paragraphById.put(id, paragraph);
            order.put(id, order.size());
            paragraphs.add(new OutlineParagraph(id, new ParagraphText(paragraph).text(), styleOf(paragraph),
                    isListItem(paragraph), holdsPicture(paragraph),
                    DocxXml.ancestor(paragraph, DocxXml.W, "txbxContent", root) != null,
                    row == null ? null : rowIds.get(row), cellNumber));
        }
    }

    private List<Element> copiesOf(String paragraphId) {
        Element paragraph = paragraphById.get(paragraphId);
        if (paragraph == null) {
            throw new IllegalArgumentException("no paragraph " + paragraphId);
        }
        Element older = fallbackOf.get(paragraph);
        return older == null ? List.of(paragraph) : List.of(paragraph, older);
    }

    private static void append(Element paragraph, String text) {
        List<Element> texts = ownTexts(paragraph);
        if (!texts.isEmpty()) {
            Element last = texts.getLast();
            last.setTextContent(last.getTextContent() + text);
            last.setAttributeNS(DocxXml.XML_NS, "xml:space", "preserve");
            return;
        }
        Document document = paragraph.getOwnerDocument();
        Element run = DocxXml.element(document, DocxXml.W, "w:r");
        DocxXml.children(paragraph, DocxXml.W, "pPr").stream().findFirst()
                .flatMap(properties -> DocxXml.children(properties, DocxXml.W, "rPr").stream().findFirst())
                .ifPresent(mark -> run.appendChild(mark.cloneNode(true)));
        Element content = DocxXml.element(document, DocxXml.W, "w:t");
        content.setAttributeNS(DocxXml.XML_NS, "xml:space", "preserve");
        content.setTextContent(text);
        run.appendChild(content);
        paragraph.appendChild(run);
    }

    private static @Nullable Element blockOf(Element element, @Nullable Element root) {
        Element block = element;
        while (block != null && block.getParentNode() != root) {
            block = block.getParentNode() instanceof Element parent ? parent : null;
        }
        return block;
    }

    private static @Nullable Element nextElement(Element element) {
        for (var node = element.getNextSibling(); node != null; node = node.getNextSibling()) {
            if (node instanceof Element sibling) {
                return sibling;
            }
        }
        return null;
    }

    private static List<Element> ownTexts(Element paragraph) {
        return DocxXml.descendants(paragraph, DocxXml.W, "t").stream()
                .filter(text -> DocxXml.ancestor(text, DocxXml.W, "p", null) == paragraph)
                .toList();
    }

    private static @Nullable String styleOf(Element paragraph) {
        return DocxXml.children(paragraph, DocxXml.W, "pPr").stream().findFirst()
                .flatMap(properties -> DocxXml.children(properties, DocxXml.W, "pStyle").stream().findFirst())
                .map(style -> style.getAttributeNS(DocxXml.W, "val"))
                .filter(value -> !value.isBlank())
                .orElse(null);
    }

    private static boolean isListItem(Element paragraph) {
        return DocxXml.children(paragraph, DocxXml.W, "pPr").stream()
                .anyMatch(properties -> !DocxXml.children(properties, DocxXml.W, "numPr").isEmpty());
    }

    /** A picture the renderer can replace: a drawing of its own holding an image, not an older VML one. */
    private static boolean holdsPicture(Element paragraph) {
        return DocxXml.descendants(paragraph, DocxXml.W, "drawing").stream()
                .filter(drawing -> DocxXml.ancestor(drawing, DocxXml.W, "p", null) == paragraph)
                .anyMatch(drawing -> !DocxXml.descendants(drawing, DocxXml.A, "blip").isEmpty());
    }

    private static boolean inFallback(Element element, Element root) {
        return DocxXml.ancestor(element, DocxXml.MC, "Fallback", root) != null;
    }

    private static Element rootOf(String partName, Document part) {
        return DocxPackage.DOCUMENT.equals(partName)
                ? DocxXml.children(part.getDocumentElement(), DocxXml.W, "body").getFirst()
                : part.getDocumentElement();
    }
}
