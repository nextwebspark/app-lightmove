package app.lightmove.api.core.docx.service;

import java.util.ArrayList;
import java.util.List;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/** What a filled part must not hold for Word to open it: what sections removed, and what copies repeated. */
final class DocxStructureRepair {

    private DocxStructureRepair() {
    }

    /**
     * Word refuses a table with no row, a cell with no paragraph or one ending on a table, and a header or text box
     * with no paragraph; a section that removed all of one leaves exactly that.
     */
    static void repair(Element root) {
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
    static void forgetIdentities(Element copy) {
        List<Element> elements = new ArrayList<>();
        NodeList all = copy.getElementsByTagName("*");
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
}
