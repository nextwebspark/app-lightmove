package app.lightmove.api.core.docx.service;

import app.lightmove.api.core.docx.constant.TemplateTagKind;
import app.lightmove.api.core.docx.model.TemplateImage;
import app.lightmove.api.core.docx.model.TemplateItems;
import app.lightmove.api.core.docx.model.TemplateSyntaxException;
import app.lightmove.api.core.docx.model.TemplateTag;
import app.lightmove.api.core.docx.model.TemplateText;
import app.lightmove.api.core.docx.model.TemplateValue;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * Fills one part — the body, a header or a footer — from a scope. A section spans the smallest piece of the layout
 * holding both its tags:
 * <ul>
 *   <li>opened and closed in one paragraph, it repeats or drops that paragraph (a bullet per item);</li>
 *   <li>across paragraphs, the paragraphs and tables between them, its tags' own paragraphs included;</li>
 *   <li>across the cells of a row, that row; across rows of one table, those rows.</li>
 * </ul>
 * A paragraph holding nothing but one section tag is dropped with it, as a standalone mustache tag drops its line.
 * Every value is inserted after the tags around it were found, so text a value brings is never read as a tag.
 */
final class TemplatePartRenderer {

    private final String partName;
    private final DocxImages images;
    private final Set<String> unresolved;

    TemplatePartRenderer(String partName, DocxImages images, Set<String> unresolved) {
        this.partName = partName;
        this.images = images;
        this.unresolved = unresolved;
    }

    void render(Element container, TemplateScope scope) {
        renderContainer(container, scope, false);
        repair(container);
    }

    /** {@code rows}: the container's children are table rows, a table's or a row-level content control's. */
    private void renderContainer(Element container, TemplateScope scope, boolean rows) {
        List<Element> units = DocxXml.children(container);
        List<Block> blocks = blocksOf(units, rows);
        int next = 0;
        for (Block block : blocks) {
            for (int unit = next; unit < block.first(); unit++) {
                renderUnit(units.get(unit), scope, rows);
            }
            expand(container, units.subList(block.first(), block.last() + 1), block, scope, rows);
            next = block.last() + 1;
        }
        for (int unit = next; unit < units.size(); unit++) {
            renderUnit(units.get(unit), scope, rows);
        }
    }

    private void renderUnit(Element unit, TemplateScope scope, boolean rows) {
        if (rows) {
            if (DocxXml.is(unit, DocxXml.W, "tr")) {
                for (Element cell : DocxXml.children(unit, DocxXml.W, "tc")) {
                    renderContainer(cell, scope, false);
                }
            } else if (DocxXml.is(unit, DocxXml.W, "sdt")) {
                contentOf(unit).ifPresent(content -> renderContainer(content, scope, true));
            }
            return;
        }
        if (DocxXml.is(unit, DocxXml.W, "p")) {
            fill(unit, scope);
            for (Element textBox : textBoxesOf(unit)) {
                renderContainer(textBox, scope, false);
            }
        } else if (DocxXml.is(unit, DocxXml.W, "tbl")) {
            renderContainer(unit, scope, true);
        } else if (DocxXml.is(unit, DocxXml.W, "sdt")) {
            contentOf(unit).ifPresent(content -> renderContainer(content, scope, false));
        }
    }

    /** The sections whose tags sit at this level of the layout, in order; deeper ones are found inside them. */
    private List<Block> blocksOf(List<Element> units, boolean rows) {
        Deque<UnitTag> open = new ArrayDeque<>();
        List<Block> blocks = new ArrayList<>();
        for (int unit = 0; unit < units.size(); unit++) {
            for (UnitTag tag : sectionTagsOf(units.get(unit), unit, rows)) {
                if (tag.placed().tag().opens()) {
                    open.push(tag);
                    continue;
                }
                if (open.isEmpty()) {
                    throw syntax(tag.placed().tag() + " closes no section");
                }
                UnitTag opener = open.pop();
                if (!opener.placed().tag().path().equals(tag.placed().tag().path())) {
                    throw syntax(tag.placed().tag() + " closes " + opener.placed().tag());
                }
                boolean insideOneCell = rows && opener.unit() == tag.unit() && opener.cell() == tag.cell();
                if (!open.isEmpty() || insideOneCell) {
                    continue;
                }
                Block block = new Block(opener.unit(), tag.unit(), opener, tag);
                if (!blocks.isEmpty() && blocks.getLast().last() >= block.first()) {
                    throw syntax(opener.placed().tag() + " shares its " + (rows ? "row" : "paragraph")
                            + " with another section: give each its own");
                }
                blocks.add(block);
            }
        }
        if (!open.isEmpty()) {
            throw syntax(open.getLast().placed().tag() + " is never closed");
        }
        return blocks;
    }

    private List<UnitTag> sectionTagsOf(Element unit, int index, boolean rows) {
        List<UnitTag> tags = new ArrayList<>();
        List<Element> paragraphs = paragraphsOf(unit, rows);
        for (int paragraph = 0; paragraph < paragraphs.size(); paragraph++) {
            Element element = paragraphs.get(paragraph);
            int cell = rows ? cellOf(unit, element) : 0;
            for (PlacedTag placed : new ParagraphText(element).tags()) {
                if (placed.tag().opens() || placed.tag().closes()) {
                    tags.add(new UnitTag(index, cell, paragraph, placed));
                }
            }
        }
        return tags;
    }

    private void expand(Element container, List<Element> range, Block block, TemplateScope scope, boolean rows) {
        List<Element> original = List.copyOf(range);
        Element anchor = original.getFirst();
        for (TemplateScope itemScope : scopesOf(block.opener().placed().tag(), scope)) {
            Element holder = (Element) container.cloneNode(false);
            for (Element unit : original) {
                holder.appendChild(unit.cloneNode(true));
            }
            List<Element> clones = DocxXml.children(holder);
            strip(clones.get(block.closer().unit() - block.first()), block.closer(), rows);
            strip(clones.get(block.opener().unit() - block.first()), block.opener(), rows);
            forgetIdentities(holder);
            renderContainer(holder, itemScope, rows);
            for (Element rendered : DocxXml.children(holder)) {
                container.insertBefore(rendered, anchor);
            }
        }
        original.forEach(container::removeChild);
    }

    private List<TemplateScope> scopesOf(TemplateTag tag, TemplateScope scope) {
        Optional<TemplateValue> value = scope.lookup(tag.path());
        boolean present = value.map(TemplateValue::isPresent).orElse(false);
        if (tag.kind() == TemplateTagKind.INVERTED) {
            return present ? List.of() : List.of(scope);
        }
        if (!present) {
            return List.of();
        }
        if (value.get() instanceof TemplateItems items) {
            return items.items().stream().map(scope::enter).toList();
        }
        return List.of(scope.enter(value.get()));
    }

    /** Takes a section tag out of a copy; a paragraph that held nothing else goes with it. */
    private void strip(Element unit, UnitTag tag, boolean rows) {
        Element paragraph = paragraphsOf(unit, rows).get(tag.paragraph());
        ParagraphText text = new ParagraphText(paragraph);
        boolean standalone = text.text().strip().length() == tag.placed().end() - tag.placed().start()
                && !holdsObjects(paragraph);
        text.replace(tag.placed().start(), tag.placed().end(), "");
        if (standalone && text.text().isBlank() && paragraph != unit) {
            paragraph.getParentNode().removeChild(paragraph);
        } else if (standalone && text.text().isBlank()) {
            unit.getParentNode().removeChild(unit);
        }
    }

    private void fill(Element paragraph, TemplateScope scope) {
        ParagraphText text = new ParagraphText(paragraph);
        List<PlacedTag> tags = text.tags();
        List<Element> pictures = picturesOf(paragraph);
        int pictureTags = (int) tags.stream().filter(tag -> tag.tag().kind() == TemplateTagKind.IMAGE).count();
        if (pictureTags > pictures.size()) {
            throw syntax("a paragraph has " + pictureTags + " picture tags and " + pictures.size() + " pictures");
        }
        int picture = pictureTags;
        for (PlacedTag placed : tags.reversed()) {
            TemplateTag tag = placed.tag();
            switch (tag.kind()) {
                case VALUE -> text.replace(placed.start(), placed.end(), textOf(tag, scope));
                case IMAGE -> {
                    placePicture(pictures.get(--picture), tag, scope);
                    text.replace(placed.start(), placed.end(), "");
                }
                default -> throw syntax(tag + " is left over after its section was matched");
            }
        }
    }

    private String textOf(TemplateTag tag, TemplateScope scope) {
        Optional<TemplateValue> value = scope.lookup(tag.path());
        if (value.isPresent() && value.get() instanceof TemplateText text) {
            return text.text();
        }
        unresolved.add(tag.path());
        return "";
    }

    private void placePicture(Element drawing, TemplateTag tag, TemplateScope scope) {
        Optional<TemplateValue> value = scope.lookup(tag.path());
        if (value.isPresent() && value.get() instanceof TemplateImage image) {
            images.place(partName, drawing, image);
            return;
        }
        if (value.isEmpty()) {
            unresolved.add(tag.path());
        }
        drawing.getParentNode().removeChild(drawing);
    }

    /**
     * Word refuses a table with no row, a cell with no paragraph or one ending on a table, and a header or text box
     * with no paragraph; a section that removed all of one leaves exactly that.
     */
    private static void repair(Element root) {
        for (Element table : DocxXml.descendants(root, DocxXml.W, "tbl").reversed()) {
            if (DocxXml.children(table, DocxXml.W, "tr").isEmpty()) {
                table.getParentNode().removeChild(table);
            }
        }
        List<Element> needParagraphs = new ArrayList<>(DocxXml.descendants(root, DocxXml.W, "tc"));
        needParagraphs.addAll(DocxXml.descendants(root, DocxXml.W, "txbxContent"));
        if (!DocxXml.is(root, DocxXml.W, "body")) {
            needParagraphs.add(root);
        }
        for (Element holder : needParagraphs) {
            List<Element> blocks = DocxXml.children(holder).stream()
                    .filter(child -> DocxXml.is(child, DocxXml.W, "p") || DocxXml.is(child, DocxXml.W, "tbl"))
                    .toList();
            if (blocks.isEmpty() || DocxXml.is(blocks.getLast(), DocxXml.W, "tbl")) {
                holder.appendChild(DocxXml.element(holder.getOwnerDocument(), DocxXml.W, "w:p"));
            }
        }
    }

    /** A copy must not repeat Word's paragraph ids or a bookmark, which Word reads as a damaged file. */
    private static void forgetIdentities(Element holder) {
        List<Element> elements = new ArrayList<>();
        NodeList all = holder.getElementsByTagName("*");
        for (int i = 0; i < all.getLength(); i++) {
            elements.add((Element) all.item(i));
        }
        for (Element element : elements) {
            element.removeAttributeNS(DocxXml.W14, "paraId");
            element.removeAttributeNS(DocxXml.W14, "textId");
            if (DocxXml.is(element, DocxXml.W, "bookmarkStart") || DocxXml.is(element, DocxXml.W, "bookmarkEnd")) {
                element.getParentNode().removeChild(element);
            }
        }
    }

    /** A row's own paragraphs, cell by cell, not those of a table or text box inside a cell; a paragraph is its own. */
    private static List<Element> paragraphsOf(Element unit, boolean rows) {
        if (!rows) {
            return DocxXml.is(unit, DocxXml.W, "p") ? List.of(unit) : List.of();
        }
        if (!DocxXml.is(unit, DocxXml.W, "tr")) {
            return List.of();
        }
        List<Element> paragraphs = new ArrayList<>();
        for (Element cell : DocxXml.children(unit, DocxXml.W, "tc")) {
            paragraphs.addAll(DocxXml.children(cell, DocxXml.W, "p"));
        }
        return paragraphs;
    }

    private static int cellOf(Element row, Element paragraph) {
        return DocxXml.children(row, DocxXml.W, "tc").indexOf((Element) paragraph.getParentNode());
    }

    private static List<Element> textBoxesOf(Element paragraph) {
        return DocxXml.descendants(paragraph, DocxXml.W, "txbxContent").stream()
                .filter(textBox -> DocxXml.ancestor(textBox, DocxXml.W, "p", null) == paragraph)
                .toList();
    }

    private static List<Element> picturesOf(Element paragraph) {
        return DocxXml.descendants(paragraph, DocxXml.W, "drawing").stream()
                .filter(drawing -> DocxXml.ancestor(drawing, DocxXml.W, "p", null) == paragraph)
                .filter(drawing -> !DocxXml.descendants(drawing, DocxXml.A, "blip").isEmpty())
                .toList();
    }

    private static boolean holdsObjects(Element paragraph) {
        return !DocxXml.descendants(paragraph, DocxXml.W, "drawing").isEmpty()
                || !DocxXml.descendants(paragraph, DocxXml.W, "pict").isEmpty()
                || !DocxXml.descendants(paragraph, DocxXml.W, "object").isEmpty();
    }

    private static Optional<Element> contentOf(Element contentControl) {
        return DocxXml.children(contentControl, DocxXml.W, "sdtContent").stream().findFirst();
    }

    private TemplateSyntaxException syntax(String problem) {
        return new TemplateSyntaxException(partName + ": " + problem);
    }

    /** A section tag, and the unit, cell and paragraph of its container it sits in. */
    private record UnitTag(int unit, int cell, int paragraph, PlacedTag placed) {}

    /** The units {@code [first, last]} one section spans, and its two tags. */
    private record Block(int first, int last, UnitTag opener, UnitTag closer) {}
}
