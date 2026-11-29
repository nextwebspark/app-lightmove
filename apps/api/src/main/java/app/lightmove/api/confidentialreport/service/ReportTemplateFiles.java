package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.core.docx.service.DocxPackage;
import app.lightmove.api.core.docx.service.DocxSanitiser;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.storage.constant.DocumentFormat;
import app.lightmove.api.core.storage.service.DocumentStore;
import app.lightmove.api.core.text.service.FileNameSanitizer;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

/**
 * An uploaded template's file: refused unless it is a Word document Uncava can keep (no PDF, nothing over 10 MB, no
 * macros, no package past {@link DocxPackage}'s bounds), cleaned by {@link DocxSanitiser}, and kept in the documents
 * bucket under the workspace's prefix. A font the PDF converter does not carry is named, since its PDF uses a close
 * match while the Word file keeps it.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class ReportTemplateFiles {

    static final long MOST_BYTES = 10L * 1024 * 1024;
    private static final String DOCX_TYPE = DocumentFormat.DOCX.contentType();

    /**
     * What the converter draws each font with: itself, or a metric twin (Carlito for Calibri, Caladea for Cambria,
     * Liberation for Arial, Times New Roman and Courier New). Symbol fonts are drawn by LibreOffice's own.
     */
    private static final Set<String> CONVERTED_FONTS = Set.of("calibri", "carlito", "cambria", "caladea", "arial",
            "helvetica", "liberation sans", "times new roman", "liberation serif", "courier new", "liberation mono",
            "noto sans", "noto serif", "open sans", "poppins", "arbutus slab", "dejavu sans", "dejavu serif",
            "symbol", "wingdings", "wingdings 2", "wingdings 3", "cambria math", "calibri light");

    private final DocumentStore store;
    private final Clock clock;

    CleanedTemplate cleaned(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw ApiException.userFacing(ErrorCode.VALIDATION_FAILED, "Choose a Word file to upload");
        }
        if (file.getSize() > MOST_BYTES) {
            throw ApiException.of(ErrorCode.REPORT_TEMPLATE_TOO_LARGE);
        }
        String fileName = FileNameSanitizer.sanitize(file.getOriginalFilename(), "template.docx");
        byte[] bytes = bytesOf(file);
        byte[] header = Arrays.copyOf(bytes, Math.min(bytes.length, DocumentFormat.HEADER_LENGTH));
        if (DocumentFormat.detect(fileName, header).filter(format -> format == DocumentFormat.DOCX).isEmpty()) {
            throw ApiException.of(ErrorCode.REPORT_TEMPLATE_NOT_WORD);
        }
        DocxPackage docx;
        try {
            docx = DocxPackage.read(bytes);
        } catch (IllegalArgumentException unreadable) {
            throw new ApiException(ErrorCode.REPORT_TEMPLATE_UNREADABLE, unreadable.getMessage());
        }
        if (DocxSanitiser.holdsMacros(docx)) {
            throw ApiException.of(ErrorCode.REPORT_TEMPLATE_HAS_MACROS);
        }
        List<String> fonts = DocxSanitiser.clean(docx, clock);
        byte[] clean = docx.write();
        List<String> unconverted = fonts.stream()
                .filter(font -> !CONVERTED_FONTS.contains(font.toLowerCase(Locale.ROOT)))
                .toList();
        return new CleanedTemplate(fileName, clean, sha256Of(clean), unconverted);
    }

    /** Kept under a key of its own, never overwritten: a row names a file only once it is there. */
    String keep(UUID workspaceId, String what, byte[] content) {
        String key = "ws/" + workspaceId + "/report-templates/" + UUID.randomUUID() + "-" + what + ".docx";
        try {
            store.put(key, new ByteArrayInputStream(content), content.length, DOCX_TYPE);
        } catch (IOException failure) {
            throw new UncheckedIOException("could not keep a report template", failure);
        }
        return key;
    }

    byte[] read(String key) {
        try (InputStream content = store.open(key)) {
            return content.readAllBytes();
        } catch (IOException failure) {
            throw new UncheckedIOException("could not read a report template", failure);
        }
    }

    /** An object left behind costs storage, never correctness: no row points at it any more. */
    void deleteQuietly(String key) {
        try {
            store.delete(key);
        } catch (IOException | RuntimeException failure) {
            log.warn("Could not delete a report template file {}; it is unreferenced and safe to sweep", key, failure);
        }
    }

    private static byte[] bytesOf(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException failure) {
            throw new UncheckedIOException("could not read an uploaded template", failure);
        }
    }

    private static String sha256Of(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    /** A template file as it is kept: its name, its cleaned bytes and their hash, and the fonts its PDF will match. */
    record CleanedTemplate(String fileName, byte[] content, String sha256, List<String> fontWarnings) {}
}
