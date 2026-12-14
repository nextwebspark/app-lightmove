package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.confidentialreport.model.CleanedTemplate;
import app.lightmove.api.core.docx.service.DocxOutline;
import app.lightmove.api.core.docx.service.DocxPackage;
import app.lightmove.api.core.docx.service.DocxSanitiser;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.pdf.service.ConvertedFonts;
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
import java.util.NoSuchElementException;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

/**
 * An uploaded template's file: refused unless it is a Word document Uncava can keep, cleaned by {@link DocxSanitiser},
 * and kept under the workspace's prefix, with the fonts its PDF will match rather than draw.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class ReportTemplateFiles {

    static final long MOST_BYTES = 10L * 1024 * 1024;
    private static final String DOCX_TYPE = DocumentFormat.DOCX.contentType();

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
        boolean macros;
        try {
            docx = DocxPackage.read(bytes);
            macros = DocxSanitiser.holdsMacros(docx);
        } catch (IllegalArgumentException unreadable) {
            throw new ApiException(ErrorCode.REPORT_TEMPLATE_UNREADABLE, unreadable.getMessage());
        }
        if (macros) {
            throw ApiException.of(ErrorCode.REPORT_TEMPLATE_HAS_MACROS);
        }
        List<String> fonts;
        byte[] clean;
        try {
            fonts = DocxSanitiser.clean(docx, clock);
            clean = docx.write();
        } catch (IllegalArgumentException | IllegalStateException | NoSuchElementException unreadable) {
            throw new ApiException(ErrorCode.REPORT_TEMPLATE_UNREADABLE, unreadable.getMessage());
        }
        outlineOf(clean);
        List<String> unconverted = fonts.stream()
                .filter(font -> !ConvertedFonts.draws(font))
                .toList();
        return new CleanedTemplate(fileName, clean, sha256Of(clean), unconverted);
    }

    /** The outline of a cleaned file: one whose parts do not hold what Word writes is refused as unreadable. */
    static DocxOutline outlineOf(byte[] cleaned) {
        try {
            return DocxOutline.of(DocxPackage.read(cleaned));
        } catch (IllegalArgumentException | IllegalStateException | NoSuchElementException unreadable) {
            throw new ApiException(ErrorCode.REPORT_TEMPLATE_UNREADABLE, unreadable.getMessage());
        }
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
}
