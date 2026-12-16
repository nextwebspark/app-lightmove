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
import java.util.stream.Stream;
import org.w3c.dom.Attr;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;

/**
 * A stranger's Word file made fit to keep as a template: nothing that reaches out, runs, or carries an earlier document's
 * past survives it. Hyperlinks stay: they are the template's own text. Every XML part is cleaned, wherever it lives
 * and however its name is cased, and what a part is comes from its relationship and content type, never its folder:
 * Word reads a package that way, so a part moved or renamed must not slip past.
 */
public final class DocxSanitiser {

    private static final String RELATIONSHIPS = DocxXml.PACKAGE_RELATIONSHIPS;
    private static final String HYPERLINK = "/hyperlink";
    private static final Pattern COMMENT_PARTS = Pattern.compile("(?i)word/(comments\\w*|people)\\.xml");
    private static final Pattern CUSTOM_XML = Pattern.compile("(?i)customXml/.*");
    private static final Pattern PICTURE = Pattern.compile("(?i).*\\.(jpe?g|png)");
    private static final Pattern REACHING_FIELD = Pattern.compile(
            "(?i)^\\s*(INCLUDEPICTURE|INCLUDETEXT|INCLUDE|DDE|DDEAUTO|LINK|IMPORT|DATABASE)\\b");
    private static final Pattern RUNNING_RELATIONSHIP = Pattern.compile(
            "(?i)/(control|activeXControlBinary|vbaProject|wordVbaData)$");
    private static final Pattern RUNNING_CONTENT_TYPE = Pattern.compile("(?i)macroenabled|vbaproject|activex");
    private static final Set<String> PARTS_DROPPED = Set.of("/metadata/thumbnail", "/custom-properties", "/afchunk",
            "/oleobject", "/package");
    private static final Set<String> HISTORY = Set.of("/comments", "/commentsextended", "/commentsids",
            "/commentsextensible", "/people", "/customxml");
    private static final String RELATIONSHIPS_TYPE = "application/vnd.openxmlformats-package.relationships+xml";
    private static final Set<String> CHANGES_DROPPED = Set.of("del", "moveFrom", "rPrChange", "pPrChange",
            "sectPrChange", "tblPrChange", "trPrChange", "tcPrChange", "tblGridChange", "numberingChange",
            "moveFromRangeStart", "moveFromRangeEnd", "moveToRangeStart", "moveToRangeEnd", "commentRangeStart",
            "commentRangeEnd");
    private static final Set<String> CHANGES_UNWRAPPED = Set.of("ins", "moveTo");

    private DocxSanitiser() {
    }

    /**
     * Macros or ActiveX controls, by their part, content type or relationship wherever they are kept: their code is
     * never kept, and a template without it is not what was uploaded.
     */
    public static boolean holdsMacros(DocxPackage docx) {
        if (docx.partNames().stream().map(name -> name.toLowerCase(Locale.ROOT))
                .anyMatch(name -> name.endsWith("vbaproject.bin") || name.startsWith("word/activex/"))) {
            return true;
        }
        // Read as XML, never as UTF-8 text: a part saved as UTF-16, or a type spelled with character references
        // ("&#99;ontrol"), reads the same to Word and slipped past a search of its bytes.
        ContentTypes types = ContentTypes.of(docx);
        boolean declared = Stream.concat(types.overrides().values().stream(), types.defaults().values().stream())
                .anyMatch(type -> RUNNING_CONTENT_TYPE.matcher(type).find());
        return declared || docx.partNames().stream()
                .filter(name -> name.toLowerCase(Locale.ROOT).endsWith(".rels"))
                .flatMap(name -> docx.xml(name).stream())
                .flatMap(relationships -> DocxXml.descendants(relationships.getDocumentElement(), RELATIONSHIPS,
                        "Relationship").stream())
                .anyMatch(relationship -> RUNNING_RELATIONSHIP.matcher(relationship.getAttribute("Type").strip())
                        .find());
    }

    /** Cleans {@code docx} in place and answers the fonts its text asks for, for the converter's warning. */
    public static List<String> clean(DocxPackage docx, Clock clock) {
        ContentTypes types = ContentTypes.of(docx);
        Map<String, Set<String>> removedRelationships = dropExternalAndHistory(docx);
        for (String partName : List.copyOf(docx.partNames())) {
            if (docx.part(partName).isEmpty()) {
                continue;
            }
            String type = types.of(partName);
            if (COMMENT_PARTS.matcher(partName).matches() || CUSTOM_XML.matcher(partName).matches()
                    || type.contains("oleobject")) {
                docx.remove(partName);
            } else if (isCleanedXml(partName, type)) {
                docx.xml(partName).ifPresent(part -> {
                    boolean changed = cleanPart(part.getDocumentElement(),
                            removedRelationships.getOrDefault(partName.toLowerCase(Locale.ROOT), Set.of()));
                    if (dropReachingFields(part.getDocumentElement()) || changed) {
                        docx.putXml(partName, part);
                    }
                });
            } else if (PICTURE.matcher(partName).matches()) {
                docx.part(partName).ifPresent(image -> docx.put(partName, withoutMetadata(image)));
            }
        }
        dropOverridesOfMissingParts(docx);
        DocxPropertiesWriter.write(docx, DocxProperties.NONE, clock);
        return fontsOf(docx);
    }

    /**
     * External targets (not hyperlinks), the parts this sanitiser removes (comments, the people who made them, the
     * custom XML a bound content control reads) and the parts that carry an earlier document or another program (its
     * thumbnail, custom properties, an imported chunk, an embedded OLE object or package). Answers the ids removed by
     * the part they belonged to, its name lower-cased: an id means nothing outside its own part.
     */
    private static Map<String, Set<String>> dropExternalAndHistory(DocxPackage docx) {
        Map<String, Set<String>> removed = new HashMap<>();
        for (String partName : List.copyOf(docx.partNames())) {
            if (!partName.toLowerCase(Locale.ROOT).endsWith(".rels") || docx.part(partName).isEmpty()) {
                continue;
            }
            String source = sourceOf(partName);
            Document relationships = docx.xml(partName).orElseThrow();
            boolean changed = false;
            for (Element relationship : DocxXml.descendants(relationships.getDocumentElement(), RELATIONSHIPS,
                    "Relationship")) {
                String type = relationship.getAttribute("Type").toLowerCase(Locale.ROOT);
                String target = relationship.getAttribute("Target");
                boolean external = "External".equalsIgnoreCase(relationship.getAttribute("TargetMode"));
                boolean history = HISTORY.stream().anyMatch(type::endsWith)
                        || target.toLowerCase(Locale.ROOT).contains("customxml/");
                boolean dropsPart = !external && (history || PARTS_DROPPED.stream().anyMatch(type::endsWith));
                if ((external && !type.endsWith(HYPERLINK)) || history || dropsPart) {
                    removed.computeIfAbsent(source.toLowerCase(Locale.ROOT), part -> new HashSet<>())
                            .add(relationship.getAttribute("Id"));
                    relationship.getParentNode().removeChild(relationship);
                    changed = true;
                }
                if (dropsPart) {
                    removeWithItsRelationships(docx, partOf(source, target));
                }
            }
            if (changed) {
                docx.putXml(partName, relationships);
            }
        }
        return removed;
    }

    /** {@code name} and its own relationships, matched as Word matches a part name: ignoring case. */
    private static void removeWithItsRelationships(DocxPackage docx, String name) {
        Set<String> gone = Set.of(name.toLowerCase(Locale.ROOT),
                DocxPackage.relationshipsOf(name).toLowerCase(Locale.ROOT));
        List.copyOf(docx.partNames()).stream().filter(part -> gone.contains(part.toLowerCase(Locale.ROOT)))
                .forEach(docx::remove);
    }

    /** Every XML part but the package's own bookkeeping, which is cleaned on its own terms. */
    private static boolean isCleanedXml(String partName, String type) {
        String name = partName.toLowerCase(Locale.ROOT);
        boolean xml = type.endsWith("+xml") || type.equals("application/xml") || type.equals("text/xml")
                || name.endsWith(".xml");
        return xml && !name.endsWith(".rels") && !type.equals(RELATIONSHIPS_TYPE)
                && !partName.equals(DocxPackage.CONTENT_TYPES);
    }

    /** {@code word/_rels/document.xml.rels} → {@code word/document.xml}; the package's own → "". */
    private static String sourceOf(String relationshipsPart) {
        int folder = relationshipsPart.lastIndexOf("_rels/");
        if (folder < 0) {
            throw new IllegalArgumentException("a relationships part outside a _rels folder");
        }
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
     * A field that fetches or runs something when it is updated (a linked picture or file, DDE, a database query) loses
     * its instruction and keeps the text it last showed. A run may hold a field's begin, instruction and separator all
     * at once, so a field is read from every piece of every run, in order. Answers whether anything changed.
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
            for (Element piece : DocxXml.children(run)) {
                if (DocxXml.is(piece, DocxXml.W, "rPr")) {
                    continue;
                }
                String type = DocxXml.is(piece, DocxXml.W, "fldChar")
                        ? piece.getAttributeNS(DocxXml.W, "fldCharType") : "";
                open.forEach(field -> field.holds(piece));
                if ("begin".equals(type)) {
                    open.push(new OpenField(piece));
                    continue;
                }
                OpenField innermost = open.peek();
                if (innermost == null) {
                    continue;
                }
                if ("separate".equals(type)) {
                    innermost.separated = true;
                } else if ("end".equals(type)) {
                    open.pop();
                    if (innermost.separated) {
                        innermost.pieces.add(piece);
                    }
                    if (REACHING_FIELD.matcher(innermost.instruction).find()) {
                        gone.addAll(innermost.pieces);
                    }
                } else if (!innermost.separated && DocxXml.is(piece, DocxXml.W, "instrText")) {
                    innermost.instruction.append(piece.getTextContent());
                }
            }
        }
        for (Element piece : gone) {
            Node run = piece.getParentNode();
            if (run == null) {
                continue;
            }
            run.removeChild(piece);
            if (run.getParentNode() != null && DocxXml.children((Element) run).stream()
                    .allMatch(left -> DocxXml.is(left, DocxXml.W, "rPr"))) {
                run.getParentNode().removeChild(run);
            }
        }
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
        Set<String> held = new HashSet<>();
        docx.partNames().forEach(name -> held.add(name.toLowerCase(Locale.ROOT)));
        docx.xml(DocxPackage.CONTENT_TYPES).ifPresent(types -> {
            boolean changed = false;
            for (Element override : DocxXml.descendants(types.getDocumentElement(), DocxXml.CONTENT_TYPES,
                    "Override")) {
                String part = override.getAttribute("PartName");
                if (part.startsWith("/") && !held.contains(part.substring(1).toLowerCase(Locale.ROOT))) {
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

    /**
     * A field met while walking a part's runs: the pieces of runs from its begin to its separator (a field nested in
     * its instruction included), its own instruction, and whether its result has begun.
     */
    private static final class OpenField {

        private final List<Element> pieces = new ArrayList<>();
        private final StringBuilder instruction = new StringBuilder();
        private boolean separated;

        private OpenField(Element begin) {
            pieces.add(begin);
        }

        private void holds(Element piece) {
            if (!separated) {
                pieces.add(piece);
            }
        }
    }

    /** What the package declares each part to be: by its own override, else by its extension's default. */
    private record ContentTypes(Map<String, String> overrides, Map<String, String> defaults) {

        static ContentTypes of(DocxPackage docx) {
            Map<String, String> overrides = new HashMap<>();
            Map<String, String> defaults = new HashMap<>();
            docx.xml(DocxPackage.CONTENT_TYPES).ifPresent(types -> {
                Element root = types.getDocumentElement();
                DocxXml.descendants(root, DocxXml.CONTENT_TYPES, "Override").forEach(override -> overrides.put(
                        override.getAttribute("PartName").replaceFirst("^/", "").toLowerCase(Locale.ROOT),
                        override.getAttribute("ContentType").toLowerCase(Locale.ROOT)));
                DocxXml.descendants(root, DocxXml.CONTENT_TYPES, "Default").forEach(entry -> defaults.put(
                        entry.getAttribute("Extension").toLowerCase(Locale.ROOT),
                        entry.getAttribute("ContentType").toLowerCase(Locale.ROOT)));
            });
            return new ContentTypes(overrides, defaults);
        }

        String of(String partName) {
            String name = partName.toLowerCase(Locale.ROOT);
            String override = overrides.get(name);
            if (override != null) {
                return override;
            }
            int dot = name.lastIndexOf('.');
            return dot < 0 ? "" : defaults.getOrDefault(name.substring(dot + 1), "");
        }
    }
}
