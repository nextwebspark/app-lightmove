package app.lightmove.api.migration.service;

import app.lightmove.api.core.migration.constant.SourceSystem;
import app.lightmove.api.migration.constant.BundleProblemCode;
import app.lightmove.api.migration.model.BundleProblem;
import app.lightmove.api.migration.model.BundleReport;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.channels.SeekableByteChannel;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipException;
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry;
import org.apache.commons.compress.archivers.zip.ZipFile;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Checks a migration bundle (docs/migration-bundle.md) against {@link BundleSchema} before anything is loaded from it:
 * the manifest, every record's fields, every id unique within its entity, every reference resolving, and every
 * attachment present with the size and SHA-256 its records state. Reads the zip in place and extracts nothing. Two
 * passes, so memory holds the ids rather than the references: the first checks fields and collects ids, the second
 * resolves references. The zip is read through a seekable channel, so a bundle is checked where it is stored
 * ({@link StoredBundleChannel}) without an instance holding it.
 */
@Component
public class BundleValidator {

    public static final String MANIFEST = "manifest.json";
    public static final String ATTACHMENTS = "attachments/";
    public static final int MAX_LISTED = 500;
    public static final int MAX_LINE_CHARS = 4 * 1024 * 1024;
    public static final int MAX_MANIFEST_BYTES = 1024 * 1024;
    /** A file named by two records with two sizes is read no further than this: neither size can be trusted. */
    public static final long MAX_ATTACHMENT_BYTES = 2L * 1024 * 1024 * 1024;

    private final JsonMapper json = JsonMapper.builder().enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION).build();
    private final BundleSchema schema = BundleSchema.load(json);

    public BundleReport validate(Path bundle) {
        try {
            return validate(Files.newByteChannel(bundle, StandardOpenOption.READ), bundle.getFileName().toString());
        } catch (IOException unreadable) {
            throw new UncheckedIOException("The bundle could not be read", unreadable);
        }
    }

    /** Closes the channel. {@code name} is what a problem with the zip as a whole names. */
    public BundleReport validate(SeekableByteChannel bundle, String name) {
        Problems problems = new Problems();
        try (ZipFile zip = open(bundle)) {
            return validate(zip, problems);
        } catch (ZipException notZip) {
            problems.add(new BundleProblem(name, 0, null, BundleProblemCode.NOT_A_BUNDLE, null));
            return problems.report(null, Map.of());
        } catch (IOException unreadable) {
            throw new UncheckedIOException("The bundle could not be read", unreadable);
        }
    }

    /** What a sink is handed for each record of a bundle. */
    public interface RecordSink {
        void accept(String entity, long line, JsonNode record);
    }

    /**
     * Every record of a bundle {@link #validate} passed, entity by entity in the manifest's order. Closes the channel.
     * Asked of a bundle that did not pass, it hands over whatever it can read and skips the rest.
     */
    public void forEachRecord(SeekableByteChannel bundle, RecordSink sink) {
        try (ZipFile zip = open(bundle)) {
            ZipArchiveEntry manifestEntry = zip.getEntry(MANIFEST);
            if (manifestEntry == null) {
                return;
            }
            JsonNode manifest;
            try (InputStream in = zip.getInputStream(manifestEntry)) {
                manifest = json.readTree(in.readNBytes(MAX_MANIFEST_BYTES));
            }
            for (Map.Entry<String, JsonNode> entry : manifest.path("files").properties()) {
                String path = entry.getValue().path("path").asString("");
                if (!schema.entityNames().contains(entry.getKey()) || zip.getEntry(path) == null || isUnsafe(path)) {
                    continue;
                }
                readRecords(zip, path, Problems.IGNORED, (record, line) -> sink.accept(entry.getKey(), line, record));
            }
        } catch (IOException unreadable) {
            throw new UncheckedIOException("The bundle could not be read", unreadable);
        }
    }

    /** @throws ZipException when the bytes are not a zip, which commons-compress reports wrapped in an IOException */
    private static ZipFile open(SeekableByteChannel bundle) throws IOException {
        try {
            // Each entry's local header is read when the entry is, in order, not all of them as the zip opens: read in
            // the central directory's order they can jump about a stored bundle and fetch a part for each.
            return ZipFile.builder().setSeekableByteChannel(bundle).setCharset(StandardCharsets.UTF_8)
                    .setIgnoreLocalFileHeader(true).get();
        } catch (IOException | RuntimeException unopened) {
            bundle.close();
            for (Throwable cause = unopened; cause != null; cause = cause.getCause()) {
                if (cause instanceof ZipException notZip) {
                    throw notZip;
                }
            }
            throw unopened;
        }
    }

    private BundleReport validate(ZipFile zip, Problems problems) throws IOException {
        List<String> names = Collections.list(zip.getEntries()).stream().map(ZipArchiveEntry::getName).toList();
        names.stream().filter(BundleValidator::isUnsafe)
                .forEach(name -> problems.add(new BundleProblem(name, 0, null, BundleProblemCode.UNSAFE_PATH, null)));
        // A name the zip holds twice is two files to whoever streams it: one could pass here and the other be loaded.
        Set<String> entryNames = new HashSet<>();
        names.stream().filter(name -> !entryNames.add(name)).distinct()
                .forEach(name -> problems.add(new BundleProblem(name, 0, null, BundleProblemCode.DUPLICATE_ENTRY,
                        null)));
        ZipArchiveEntry manifestEntry = zip.getEntry(MANIFEST);
        if (manifestEntry == null) {
            problems.add(new BundleProblem(MANIFEST, 0, null, BundleProblemCode.MISSING_MANIFEST, null));
            return problems.report(null, Map.of());
        }
        JsonNode manifest;
        try (InputStream in = zip.getInputStream(manifestEntry)) {
            byte[] bytes = in.readNBytes(MAX_MANIFEST_BYTES + 1);
            if (bytes.length > MAX_MANIFEST_BYTES) {
                problems.add(new BundleProblem(MANIFEST, 0, null, BundleProblemCode.MANIFEST_TOO_LARGE, null));
                return problems.report(null, Map.of());
            }
            manifest = json.readTree(bytes);
        } catch (JacksonException malformed) {
            problems.add(new BundleProblem(MANIFEST, 0, null, BundleProblemCode.NOT_JSON, null));
            return problems.report(null, Map.of());
        }
        schema.check(manifest, schema.manifest(), "", problems.at(MANIFEST, 0, null));
        SourceSystem source = sourceOf(manifest);

        Map<String, String> files = new LinkedHashMap<>();
        Map<String, Long> declared = new LinkedHashMap<>();
        for (Map.Entry<String, JsonNode> entry : manifest.path("files").properties()) {
            if (!schema.entityNames().contains(entry.getKey())) {
                problems.add(new BundleProblem(MANIFEST, 0, null, BundleProblemCode.UNKNOWN_ENTITY,
                        "files." + entry.getKey()));
                continue;
            }
            String path = entry.getValue().path("path").asString("");
            if (path.isEmpty() || zip.getEntry(path) == null || isUnsafe(path)) {
                problems.add(new BundleProblem(MANIFEST, 0, null, BundleProblemCode.MISSING_FILE,
                        "files." + entry.getKey()));
                continue;
            }
            files.put(entry.getKey(), path);
            declared.put(entry.getKey(), entry.getValue().path("count").asLong(-1));
        }

        Map<String, Set<String>> ids = new HashMap<>();
        Map<String, Long> attachments = new HashMap<>();
        Map<String, Long> counts = new LinkedHashMap<>();
        for (Map.Entry<String, String> file : files.entrySet()) {
            String entity = file.getKey();
            Set<String> seen = ids.computeIfAbsent(entity, ignored -> new HashSet<>());
            long records = readRecords(zip, file.getValue(), problems, (record, line) -> {
                String id = idOf(record);
                BundleSchema.Findings findings = problems.at(file.getValue(), line, id);
                schema.check(record, schema.entity(entity), "", new FieldsOnly(findings, attachments, problems,
                        file.getValue(), line, id));
                if (id != null && !seen.add(id)) {
                    findings.problem(BundleProblemCode.DUPLICATE_ID, "id");
                }
            });
            counts.put(entity, records);
            if (records != declared.get(entity)) {
                problems.add(new BundleProblem(MANIFEST, 0, null, BundleProblemCode.COUNT_MISMATCH,
                        "files." + entity + ".count"));
            }
        }

        for (Map.Entry<String, String> file : files.entrySet()) {
            String entity = file.getKey();
            readRecords(zip, file.getValue(), Problems.IGNORED, (record, line) -> {
                String id = idOf(record);
                schema.check(record, schema.entity(entity), "", new ReferencesOnly(ids, problems.at(file.getValue(),
                        line, id)));
            });
        }

        checkAttachments(zip, attachments, problems);
        return problems.report(source, counts);
    }

    private interface RecordVisitor {
        void visit(JsonNode record, long line);
    }

    private long readRecords(ZipFile zip, String path, Problems problems, RecordVisitor visitor) throws IOException {
        long records = 0;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(zip.getInputStream(zip.getEntry(path)),
                StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT)))) {
            long line = 0;
            StringBuilder text = new StringBuilder();
            while (true) {
                text.setLength(0);
                boolean tooLong = false;
                int read;
                while ((read = reader.read()) != -1 && read != '\n') {
                    if (text.length() < MAX_LINE_CHARS) {
                        text.append((char) read);
                    } else {
                        tooLong = true;
                    }
                }
                if (read == -1 && text.isEmpty() && !tooLong) {
                    break;
                }
                line++;
                if (tooLong) {
                    problems.add(new BundleProblem(path, line, null, BundleProblemCode.LINE_TOO_LONG, null));
                    continue;
                }
                String content = text.toString().strip();
                if (content.isEmpty()) {
                    continue;
                }
                records++;
                JsonNode record;
                try {
                    record = json.readTree(content);
                } catch (JacksonException malformed) {
                    problems.add(new BundleProblem(path, line, null, BundleProblemCode.NOT_JSON, null));
                    continue;
                }
                if (!record.isObject()) {
                    problems.add(new BundleProblem(path, line, null, BundleProblemCode.WRONG_TYPE, null));
                    continue;
                }
                visitor.visit(record, line);
            }
        } catch (CharacterCodingException notUtf8) {
            problems.add(new BundleProblem(path, 0, null, BundleProblemCode.NOT_JSON, null));
        }
        return records;
    }

    private static void checkAttachments(ZipFile zip, Map<String, Long> attachments, Problems problems)
            throws IOException {
        // Read in the order they are stored: a bundle read where it is stored holds one part at a time, so reading
        // out of order would fetch a part again for every file.
        List<Map.Entry<String, Long>> ordered = attachments.entrySet().stream()
                .sorted(Comparator.comparingLong(attachment -> storedAt(zip, attachment.getKey())))
                .toList();
        for (Map.Entry<String, Long> attachment : ordered) {
            String path = ATTACHMENTS + attachment.getKey();
            ZipArchiveEntry entry = zip.getEntry(path);
            if (entry == null) {
                problems.add(new BundleProblem(path, 0, null, BundleProblemCode.MISSING_ATTACHMENT, null));
                continue;
            }
            // Read no further than the size the records state: a highly compressed entry is not inflated in full to
            // prove it is too big.
            long declared = attachment.getValue();
            long limit = declared >= 0 ? declared + 1 : MAX_ATTACHMENT_BYTES;
            MessageDigest digest = sha256();
            long size = 0;
            try (InputStream in = new DigestInputStream(zip.getInputStream(entry), digest)) {
                byte[] buffer = new byte[64 * 1024];
                int read;
                while (size < limit && (read = in.read(buffer, 0, (int) Math.min(buffer.length, limit - size))) != -1) {
                    size += read;
                }
            }
            if (declared < 0 || size != declared) {
                if (declared >= 0) {
                    problems.add(new BundleProblem(path, 0, null, BundleProblemCode.ATTACHMENT_SIZE_MISMATCH, null));
                }
                continue;
            }
            if (!HexFormat.of().formatHex(digest.digest()).equals(attachment.getKey())) {
                problems.add(new BundleProblem(path, 0, null, BundleProblemCode.ATTACHMENT_CHECKSUM_MISMATCH, null));
            }
        }
    }

    private static long storedAt(ZipFile zip, String sha256) {
        ZipArchiveEntry entry = zip.getEntry(ATTACHMENTS + sha256);
        return entry == null ? Long.MAX_VALUE : entry.getLocalHeaderOffset();
    }

    private static @Nullable String idOf(JsonNode record) {
        return record.path("id").isString() ? record.get("id").asString() : null;
    }

    private static @Nullable SourceSystem sourceOf(JsonNode manifest) {
        String system = manifest.path("source").path("system").asString("");
        for (SourceSystem known : SourceSystem.values()) {
            if (known.name().equals(system)) {
                return known;
            }
        }
        return null;
    }

    private static boolean isUnsafe(String name) {
        return name.startsWith("/") || name.startsWith("\\") || name.contains("..") || name.contains(":");
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException unavailable) {
            throw new IllegalStateException(unavailable);
        }
    }

    /** First pass: field problems and attachments; references wait for every id to be known. */
    private record FieldsOnly(BundleSchema.Findings findings, Map<String, Long> attachments, Problems problems,
                              String file, long line, @Nullable String id) implements BundleSchema.Findings {

        @Override
        public void problem(BundleProblemCode code, String field) {
            findings.problem(code, field);
        }

        @Override
        public void reference(String entity, String referencedId, String field) {
        }

        /** One file named by two records with two sizes cannot match both, and no file has a negative size. */
        @Override
        public void attachment(String sha256, long size, String field) {
            if (size < 0) {
                problems.add(new BundleProblem(file, line, id, BundleProblemCode.ATTACHMENT_SIZE_MISMATCH, field));
                return;
            }
            Long known = attachments.putIfAbsent(sha256, size);
            if (known != null && known != size) {
                attachments.put(sha256, -1L);
                problems.add(new BundleProblem(file, line, id, BundleProblemCode.ATTACHMENT_SIZE_MISMATCH, field));
            }
        }
    }

    /** Second pass: only whether each reference names a record of its entity. */
    private record ReferencesOnly(Map<String, Set<String>> ids, BundleSchema.Findings findings)
            implements BundleSchema.Findings {

        @Override
        public void problem(BundleProblemCode code, String field) {
        }

        @Override
        public void reference(String entity, String referencedId, String field) {
            if (!ids.getOrDefault(entity, Set.of()).contains(referencedId)) {
                findings.problem(BundleProblemCode.UNRESOLVED_REFERENCE, field);
            }
        }

        @Override
        public void attachment(String sha256, long size, String field) {
        }
    }

    /** The first {@link #MAX_LISTED} problems, and how many there were. */
    private static final class Problems {

        static final Problems IGNORED = new Problems();

        private final List<BundleProblem> listed = new ArrayList<>();
        private long count;

        void add(BundleProblem problem) {
            if (this == IGNORED) {
                return;
            }
            count++;
            if (listed.size() < MAX_LISTED) {
                listed.add(problem);
            }
        }

        BundleSchema.Findings at(String file, long line, @Nullable String id) {
            return new BundleSchema.Findings() {
                @Override
                public void problem(BundleProblemCode code, String field) {
                    add(new BundleProblem(file, line, id, code, field));
                }

                @Override
                public void reference(String entity, String referencedId, String field) {
                }

                @Override
                public void attachment(String sha256, long size, String field) {
                }
            };
        }

        BundleReport report(@Nullable SourceSystem source, Map<String, Long> counts) {
            return new BundleReport(source, Collections.unmodifiableMap(new LinkedHashMap<>(counts)),
                    List.copyOf(listed), count);
        }
    }
}
