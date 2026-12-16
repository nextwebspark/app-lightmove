package app.lightmove.api.migration.service;

import static org.assertj.core.api.Assertions.assertThat;

import app.lightmove.api.core.storage.service.DocumentStore;
import app.lightmove.api.core.storage.service.FilesystemDocumentStore;
import app.lightmove.api.migration.model.BundleReport;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.SeekableByteChannel;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A bundle stored in parts reads as the one zip it was, seeks and all, so it is checked where it is stored. */
class StoredBundleChannelTest {

    private static final int PART_SIZE = 97;

    @TempDir java.nio.file.Path directory;

    @Test
    @DisplayName("read through its parts, the bundle is the bytes it was, from any position")
    void readsThePartsAsOneFile() throws IOException {
        byte[] bytes = bundle();
        SeekableByteChannel channel = stored(bytes);

        assertThat(readAll(channel)).isEqualTo(bytes);
        channel.position(PART_SIZE * 2L - 3);
        ByteBuffer across = ByteBuffer.allocate(10);
        assertThat(channel.read(across)).isEqualTo(10);
        assertThat(across.array()).isEqualTo(Arrays.copyOfRange(bytes, PART_SIZE * 2 - 3, PART_SIZE * 2 + 7));
        channel.position(bytes.length);
        assertThat(channel.read(ByteBuffer.allocate(4))).isEqualTo(-1);
    }

    @Test
    @DisplayName("the validator checks a stored bundle and hands over its records, without a copy on disk")
    void theValidatorReadsAStoredBundle() throws IOException {
        byte[] bytes = bundle();
        BundleValidator validator = new BundleValidator();

        BundleReport report = validator.validate(stored(bytes), "stored.zip");
        List<String> records = new ArrayList<>();
        validator.forEachRecord(stored(bytes), (entity, line, record) ->
                records.add(entity + ":" + line + ":" + record.get("id").asString()));

        assertThat(report.problems()).isEmpty();
        assertThat(report.recordCounts()).containsEntry("person", 2L);
        assertThat(records).containsExactly("person:1:p1", "person:2:p2");
    }

    private SeekableByteChannel stored(byte[] bytes) throws IOException {
        DocumentStore store = new FilesystemDocumentStore(directory);
        List<String> keys = new ArrayList<>();
        for (int offset = 0, part = 0; offset < bytes.length; offset += PART_SIZE, part++) {
            byte[] slice = Arrays.copyOfRange(bytes, offset, Math.min(bytes.length, offset + PART_SIZE));
            String key = "ws/test/migrations/m/bundle/u/" + part;
            store.put(key, new ByteArrayInputStream(slice), slice.length, "application/octet-stream");
            keys.add(key);
        }
        return new StoredBundleChannel(store, keys, PART_SIZE, bytes.length, () -> { });
    }

    private static byte[] readAll(SeekableByteChannel channel) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteBuffer buffer = ByteBuffer.allocate(13);
        while (channel.read(buffer) != -1) {
            out.write(buffer.array(), 0, buffer.position());
            buffer.clear();
        }
        return out.toByteArray();
    }

    private static byte[] bundle() throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry("manifest.json"));
            zip.write("""
                    {"format":"uncava-migration-bundle","version":1,
                     "source":{"system":"SPREADSHEET","exported_at":"2026-11-01T09:00:00Z"},
                     "files":{"person":{"path":"person.jsonl","count":2}}}""".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("person.jsonl"));
            zip.write("""
                    {"id":"p1","full_name":"Layla Haddad"}
                    {"id":"p2","full_name":"Omar Said"}
                    """.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return bytes.toByteArray();
    }
}
