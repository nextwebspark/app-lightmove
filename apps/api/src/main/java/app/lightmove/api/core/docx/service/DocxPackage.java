package app.lightmove.api.core.docx.service;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

/**
 * A Word file as its parts, in the order it held them, read within {@code DocxFormatReader}'s bounds: a template may be
 * a stranger's, so its entries are counted and inflated one by one and a zip bomb stops mid-way. No one part may unpack
 * past {@link #MAX_PART_BYTES}, every part is parsed whole into memory, and no two parts may share a name however it is
 * cased, as Word reads names: two copies of one part would let the file show one and be cleaned as the other.
 */
public final class DocxPackage {

    public static final String DOCUMENT = "word/document.xml";
    public static final String CONTENT_TYPES = "[Content_Types].xml";
    public static final String CORE_PROPERTIES = "docProps/core.xml";
    public static final String APP_PROPERTIES = "docProps/app.xml";

    static final int MAX_ENTRIES = 1_000;
    static final long MAX_INFLATED_BYTES = 64L * 1024 * 1024;
    static final long MAX_PART_BYTES = 16L * 1024 * 1024;

    private static final Pattern TEMPLATED_PART = Pattern.compile("word/(document|header\\d*|footer\\d*)\\.xml");

    private final Map<String, byte[]> parts;

    private DocxPackage(Map<String, byte[]> parts) {
        this.parts = parts;
    }

    public static DocxPackage read(byte[] docx) {
        Map<String, byte[]> parts = new LinkedHashMap<>();
        Set<String> names = new HashSet<>();
        long inflated = 0;
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(docx))) {
            byte[] buffer = new byte[8192];
            for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                if (parts.size() >= MAX_ENTRIES) {
                    throw new IllegalArgumentException("a Word file holds more than " + MAX_ENTRIES + " parts");
                }
                if (entry.isDirectory()) {
                    continue;
                }
                if (!names.add(entry.getName().toLowerCase(Locale.ROOT))) {
                    throw new IllegalArgumentException("a Word file holds two parts named " + entry.getName());
                }
                ByteArrayOutputStream part = new ByteArrayOutputStream();
                for (int read = zip.read(buffer); read >= 0; read = zip.read(buffer)) {
                    inflated += read;
                    if (inflated > MAX_INFLATED_BYTES) {
                        throw new IllegalArgumentException("a Word file unpacks past " + MAX_INFLATED_BYTES + " bytes");
                    }
                    if (part.size() + read > MAX_PART_BYTES) {
                        throw new IllegalArgumentException("a part of a Word file unpacks past " + MAX_PART_BYTES
                                + " bytes");
                    }
                    part.write(buffer, 0, read);
                }
                parts.put(entry.getName(), part.toByteArray());
            }
        } catch (IOException failure) {
            throw new IllegalArgumentException("not a readable Word file", failure);
        }
        if (!parts.containsKey(DOCUMENT) || !parts.containsKey(CONTENT_TYPES)) {
            throw new IllegalArgumentException("not a Word document: no " + DOCUMENT + " or " + CONTENT_TYPES);
        }
        return new DocxPackage(parts);
    }

    public static DocxPackage of(Map<String, byte[]> parts) {
        return new DocxPackage(new LinkedHashMap<>(parts));
    }

    public Set<String> partNames() {
        return parts.keySet();
    }

    public Optional<byte[]> part(String name) {
        return Optional.ofNullable(parts.get(name));
    }

    public void put(String name, byte[] content) {
        parts.put(name, content);
    }

    public void remove(String name) {
        parts.remove(name);
    }

    public Optional<Document> xml(String name) {
        return part(name).map(DocxXml::parse);
    }

    public void putXml(String name, Document document) {
        parts.put(name, DocxXml.write(document));
    }

    /** The body, headers and footers: the parts whose text a template's tags live in, in package order. */
    public List<String> templatedParts() {
        return parts.keySet().stream().filter(name -> TEMPLATED_PART.matcher(name).matches()).toList();
    }

    /** {@code word/header1.xml} → {@code word/_rels/header1.xml.rels}. */
    public static String relationshipsOf(String partName) {
        int slash = partName.lastIndexOf('/');
        return partName.substring(0, slash + 1) + "_rels/" + partName.substring(slash + 1) + ".rels";
    }

    /** Declares {@code extension} as {@code contentType} unless the package already does. */
    public void declareExtension(String extension, String contentType) {
        Document types = xml(CONTENT_TYPES).orElseThrow();
        Element root = types.getDocumentElement();
        boolean declared = DocxXml.children(root, DocxXml.CONTENT_TYPES, "Default").stream()
                .anyMatch(entry -> extension.equalsIgnoreCase(entry.getAttribute("Extension")));
        if (!declared) {
            Element entry = types.createElementNS(DocxXml.CONTENT_TYPES, "Default");
            entry.setAttribute("Extension", extension);
            entry.setAttribute("ContentType", contentType);
            root.insertBefore(entry, root.getFirstChild());
            putXml(CONTENT_TYPES, types);
        }
    }

    public byte[] write() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            if (parts.containsKey(CONTENT_TYPES)) {
                writeEntry(zip, CONTENT_TYPES, parts.get(CONTENT_TYPES));
            }
            for (Map.Entry<String, byte[]> part : parts.entrySet()) {
                if (!part.getKey().equals(CONTENT_TYPES)) {
                    writeEntry(zip, part.getKey(), part.getValue());
                }
            }
        } catch (IOException failure) {
            throw new UncheckedIOException("a Word file could not be written", failure);
        }
        return out.toByteArray();
    }

    private static void writeEntry(ZipOutputStream zip, String name, byte[] content) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content);
        zip.closeEntry();
    }
}
