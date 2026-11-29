package app.lightmove.api.core.docx.service;

import app.lightmove.api.core.docx.model.DocxProperties;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import org.w3c.dom.Attr;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;

/**
 * A stranger's Word file made fit to keep as a template: nothing that reaches out, runs, or carries an earlier document's
 * past survives it. Hyperlinks stay: they are the template's own text.
 */
public final class DocxSanitiser {

    private static final String RELATIONSHIPS = DocxXml.PACKAGE_RELATIONSHIPS;
    private static final String HYPERLINK = "/hyperlink";
    private static final Pattern COMMENT_PARTS = Pattern.compile("word/(comments\\w*|people)\\.xml");
    private static final Pattern CUSTOM_XML = Pattern.compile("customXml/.*");
    private static final Pattern MEDIA = Pattern.compile("word/media/.*\\.(?i:jpe?g|png)");
    private static final Pattern REACHING_FIELD = Pattern.compile(
            "(?i)^\\s*(INCLUDEPICTURE|INCLUDETEXT|INCLUDE|DDE|DDEAUTO|LINK|IMPORT)\\b");
    private static final Set<String> PARTS_DROPPED = Set.of("/metadata/thumbnail", "/custom-properties", "/aFChunk");
    private static final Set<String> HISTORY = Set.of("/comments", "/commentsExtended", "/commentsIds",
            "/commentsExtensible", "/people", "/customXml");
    private static final Set<String> CHANGES_DROPPED = Set.of("del", "moveFrom", "rPrChange", "pPrChange",
            "sectPrChange", "tblPrChange", "trPrChange", "tcPrChange", "tblGridChange", "numberingChange",
            "moveFromRangeStart", "moveFromRangeEnd", "moveToRangeStart", "moveToRangeEnd", "commentRangeStart",
            "commentRangeEnd");
    private static final Set<String> CHANGES_UNWRAPPED = Set.of("ins", "moveTo");

    private DocxSanitiser() {
    }

    /** Macros or ActiveX controls: their code is never kept, and a template without it is not what was uploaded. */
    public static boolean holdsMacros(DocxPackage docx) {
        if (docx.partNames().stream().map(name -> name.toLowerCase(Locale.ROOT))
                .anyMatch(name -> name.endsWith("vbaproject.bin") || name.startsWith("word/activex/"))) {
            return true;
        }
        return docx.part(DocxPackage.CONTENT_TYPES)
                .map(types -> new String(types, StandardCharsets.UTF_8).toLowerCase(Locale.ROOT))
                .map(types -> types.contains("macroenabled") || types.contains("vbaproject"))
                .orElse(false);
    }

    /** Cleans {@code docx} in place and answers the fonts its text asks for, for the converter's warning. */
    public static List<String> clean(DocxPackage docx, Clock clock) {
        Map<String, Set<String>> removedRelationships = dropExternalAndHistory(docx);
        for (String partName : List.copyOf(docx.partNames())) {
            if (COMMENT_PARTS.matcher(partName).matches() || CUSTOM_XML.matcher(partName).matches()) {
                docx.remove(partName);
            } else if (partName.endsWith(".xml") && partName.startsWith("word/")) {
                docx.xml(partName).ifPresent(part -> {
                    boolean changed = cleanPart(part.getDocumentElement(),
                            removedRelationships.getOrDefault(partName, Set.of()));
                    if (dropReachingFields(part.getDocumentElement()) || changed) {
                        docx.putXml(partName, part);
                    }
                });
            } else if (MEDIA.matcher(partName).matches()) {
                docx.part(partName).ifPresent(image -> docx.put(partName, withoutMetadata(image)));
            }
        }
        dropOverridesOfMissingParts(docx);
        DocxPropertiesWriter.write(docx, DocxProperties.NONE, clock);
        return fontsOf(docx);
    }

    /**
     * External targets (not hyperlinks), the parts this sanitiser removes (comments, the people who made them, the
     * custom XML a bound content control reads) and the parts that carry an earlier document (its thumbnail, custom
     * properties, an imported chunk). Answers the ids removed by the part they belonged to: an id means nothing
     * outside its own part.
     */
    private static Map<String, Set<String>> dropExternalAndHistory(DocxPackage docx) {
        Map<String, Set<String>> removed = new HashMap<>();
        for (String partName : List.copyOf(docx.partNames())) {
            if (!partName.endsWith(".rels")) {
                continue;
            }
            String source = sourceOf(partName);
            Document relationships = docx.xml(partName).orElseThrow();
            boolean changed = false;
            for (Element relationship : DocxXml.descendants(relationships.getDocumentElement(), RELATIONSHIPS,
                    "Relationship")) {
                String type = relationship.getAttribute("Type");
                String target = relationship.getAttribute("Target");
                boolean external = "External".equalsIgnoreCase(relationship.getAttribute("TargetMode"));
                boolean dropsPart = !external && PARTS_DROPPED.stream().anyMatch(type::endsWith);
                boolean history = HISTORY.stream().anyMatch(type::endsWith) || target.startsWith("../customXml/");
                if ((external && !type.endsWith(HYPERLINK)) || history || dropsPart) {
                    removed.computeIfAbsent(source, part -> new HashSet<>()).add(relationship.getAttribute("Id"));
                    relationship.getParentNode().removeChild(relationship);
                    changed = true;
                }
                if (dropsPart) {
                    docx.remove(partOf(source, target));
                }
            }
            if (changed) {
                docx.putXml(partName, relationships);
            }
        }
        return removed;
    }

    /** {@code word/_rels/document.xml.rels} → {@code word/document.xml}; the package's own → "". */
    private static String sourceOf(String relationshipsPart) {
        int folder = relationshipsPart.lastIndexOf("_rels/");
        String file = relationshipsPart.substring(folder + "_rels/".length());
        return relationshipsPart.substring(0, folder) + file.substring(0, file.length() - ".rels".length());
    }

    /** A relationship's target as a part name, resolved against the folder of the part it belongs to. */
    private static String partOf(String source, String target) {
        if (target.startsWith("/")) {
            return target.substring(1);
        }
        Deque<String> path = new ArrayDeque<>();
        int folder = source.lastIndexOf('/');
        for (String segment : (folder < 0 ? "" : source.substring(0, folder)).split("/")) {
            if (!segment.isEmpty()) {
                path.addLast(segment);
            }
        }
        for (String segment : target.split("/")) {
            if ("..".equals(segment)) {
                path.pollLast();
            } else if (!segment.isEmpty() && !".".equals(segment)) {
                path.addLast(segment);
            }
        }
        return String.join("/", path);
    }

    /**
     * A field that fetches or runs something when it is updated (a linked picture or file, DDE) loses its instruction
     * and keeps the text it last showed. Answers whether anything changed.
     */
    private static boolean dropReachingFields(Element root) {
        boolean changed = false;
        for (Element simple : DocxXml.descendants(root, DocxXml.W, "fldSimple")) {
            if (simple.getParentNode() != null
                    && REACHING_FIELD.matcher(simple.getAttributeNS(DocxXml.W, "instr")).find()) {
                unwrap(simple, simple);
                changed = true;
            }
        }
        Deque<OpenField> open = new ArrayDeque<>();
        List<Element> gone = new ArrayList<>();
        for (Element run : DocxXml.descendants(root, DocxXml.W, "r")) {
            Element fieldChar = DocxXml.children(run, DocxXml.W, "fldChar").stream().findFirst().orElse(null);
            if (fieldChar != null) {
                String type = fieldChar.getAttributeNS(DocxXml.W, "fldCharType");
                if ("begin".equals(type)) {
                    open.push(new OpenField(run));
                } else if (!open.isEmpty() && "separate".equals(type)) {
                    open.peek().runs.add(run);
                    open.peek().separated = true;
                } else if (!open.isEmpty() && "end".equals(type)) {
                    OpenField field = open.pop();
                    field.runs.add(run);
                    if (REACHING_FIELD.matcher(field.instruction).find()) {
                        gone.addAll(field.runs);
                    }
                }
                continue;
            }
            List<Element> instructions = DocxXml.children(run, DocxXml.W, "instrText");
            OpenField field = open.peek();
            if (field != null && !field.separated && !instructions.isEmpty()) {
                field.runs.add(run);
                instructions.forEach(instruction -> field.instruction.append(instruction.getTextContent()));
            }
        }
        gone.stream().filter(run -> run.getParentNode() != null)
                .forEach(run -> run.getParentNode().removeChild(run));
        return changed || !gone.isEmpty();
    }

    /** Answers whether anything changed. */
    private static boolean cleanPart(Element root, Set<String> removedRelationships) {
        boolean changed = false;
        for (Element element : allElements(root)) {
            if (element.getParentNode() == null || !DocxXml.W.equals(element.getNamespaceURI())) {
                changed |= dropDanglingReferences(element, removedRelationships);
                continue;
            }
            String name = element.getLocalName();
            if (CHANGES_DROPPED.contains(name) || "attachedTemplate".equals(name) || "docVars".equals(name)) {
                element.getParentNode().removeChild(element);
                changed = true;
            } else if (CHANGES_UNWRAPPED.contains(name)) {
                unwrap(element, element);
                changed = true;
            } else if ("commentReference".equals(name)) {
                Element run = DocxXml.ancestor(element, DocxXml.W, "r", null);
                Node gone = run == null ? element : run;
                gone.getParentNode().removeChild(gone);
                changed = true;
            } else if ("sdt".equals(name) && isBound(element)) {
                DocxXml.children(element, DocxXml.W, "sdtContent").stream().findFirst()
                        .ifPresentOrElse(content -> unwrap(element, content),
                                () -> element.getParentNode().removeChild(element));
                changed = true;
            } else {
                changed |= dropDanglingReferences(element, removedRelationships);
            }
        }
        return changed;
    }

    /** An attribute naming a relationship removed: a linked picture loses the link; anything else goes whole. */
    private static boolean dropDanglingReferences(Element element, Set<String> removedRelationships) {
        if (removedRelationships.isEmpty() || element.getParentNode() == null) {
            return false;
        }
        NamedNodeMap attributes = element.getAttributes();
        List<Attr> dangling = new ArrayList<>();
        for (int i = 0; i < attributes.getLength(); i++) {
            Attr attribute = (Attr) attributes.item(i);
            if (DocxXml.R.equals(attribute.getNamespaceURI()) && removedRelationships.contains(attribute.getValue())) {
                dangling.add(attribute);
            }
        }
        for (Attr attribute : dangling) {
            if ("link".equals(attribute.getLocalName())) {
                element.removeAttributeNode(attribute);
            } else {
                element.getParentNode().removeChild(element);
                return true;
            }
        }
        return !dangling.isEmpty();
    }

    private static boolean isBound(Element contentControl) {
        return DocxXml.children(contentControl, DocxXml.W, "sdtPr").stream()
                .anyMatch(properties -> !DocxXml.children(properties, DocxXml.W, "dataBinding").isEmpty());
    }

    /** {@code content}'s children take {@code wrapper}'s place. */
    private static void unwrap(Element wrapper, Element content) {
        Node parent = wrapper.getParentNode();
        while (content.getFirstChild() != null) {
            Node child = content.getFirstChild();
            if (child instanceof Element element && DocxXml.is(element, DocxXml.W, "sdtPr")) {
                content.removeChild(child);
                continue;
            }
            parent.insertBefore(child, wrapper);
        }
        parent.removeChild(wrapper);
    }

    private static void dropOverridesOfMissingParts(DocxPackage docx) {
        docx.xml(DocxPackage.CONTENT_TYPES).ifPresent(types -> {
            boolean changed = false;
            for (Element override : DocxXml.descendants(types.getDocumentElement(), DocxXml.CONTENT_TYPES,
                    "Override")) {
                String part = override.getAttribute("PartName");
                if (part.startsWith("/") && docx.part(part.substring(1)).isEmpty()) {
                    override.getParentNode().removeChild(override);
                    changed = true;
                }
            }
            if (changed) {
                docx.putXml(DocxPackage.CONTENT_TYPES, types);
            }
        });
    }

    private static List<String> fontsOf(DocxPackage docx) {
        Set<String> fonts = new TreeSet<>();
        docx.xml("word/fontTable.xml").ifPresent(table -> DocxXml.descendants(table.getDocumentElement(), DocxXml.W,
                "font").forEach(font -> fonts.add(font.getAttributeNS(DocxXml.W, "name"))));
        fonts.remove("");
        return List.copyOf(fonts);
    }

    private static List<Element> allElements(Element root) {
        List<Element> elements = new ArrayList<>();
        elements.add(root);
        var found = root.getElementsByTagName("*");
        for (int i = 0; i < found.getLength(); i++) {
            elements.add((Element) found.item(i));
        }
        return elements;
    }

    /** A JPEG without its EXIF, XMP and comment segments; a PNG without its text and EXIF chunks. */
    static byte[] withoutMetadata(byte[] image) {
        if (image.length > 3 && (image[0] & 0xFF) == 0xFF && (image[1] & 0xFF) == 0xD8) {
            return jpegWithoutMetadata(image);
        }
        if (image.length > 8 && (image[0] & 0xFF) == 0x89 && image[1] == 'P' && image[2] == 'N' && image[3] == 'G') {
            return pngWithoutMetadata(image);
        }
        return image;
    }

    private static byte[] jpegWithoutMetadata(byte[] jpeg) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(jpeg.length);
        out.write(jpeg, 0, 2);
        int at = 2;
        while (at + 4 <= jpeg.length && (jpeg[at] & 0xFF) == 0xFF) {
            int marker = jpeg[at + 1] & 0xFF;
            if (marker == 0xDA || marker == 0xD9) {
                break;
            }
            int length = ((jpeg[at + 2] & 0xFF) << 8) | (jpeg[at + 3] & 0xFF);
            if (length < 2 || at + 2 + length > jpeg.length) {
                return jpeg;
            }
            boolean metadata = marker == 0xE1 || marker == 0xED || marker == 0xFE;
            if (!metadata) {
                out.write(jpeg, at, 2 + length);
            }
            at += 2 + length;
        }
        out.write(jpeg, at, jpeg.length - at);
        return out.toByteArray();
    }

    private static byte[] pngWithoutMetadata(byte[] png) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(png.length);
        out.write(png, 0, 8);
        int at = 8;
        while (at + 12 <= png.length) {
            int length = ByteBuffer.wrap(png, at, 4).getInt();
            if (length < 0 || at + 12 + (long) length > png.length) {
                return png;
            }
            String type = new String(png, at + 4, 4, StandardCharsets.US_ASCII);
            boolean metadata = type.equals("tEXt") || type.equals("iTXt") || type.equals("zTXt")
                    || type.equals("eXIf") || type.equals("tIME");
            if (!metadata) {
                out.write(png, at, 12 + length);
            }
            at += 12 + length;
        }
        return out.toByteArray();
    }

    /** A field met while walking a part's runs: the runs of its instruction, and whether its result has begun. */
    private static final class OpenField {

        private final List<Element> runs = new ArrayList<>();
        private final StringBuilder instruction = new StringBuilder();
        private boolean separated;

        private OpenField(Element begin) {
            runs.add(begin);
        }
    }
}
