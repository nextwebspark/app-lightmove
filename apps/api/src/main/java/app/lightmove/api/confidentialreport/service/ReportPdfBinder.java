package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.pdf.service.PdfConverter;
import app.lightmove.api.core.storage.constant.DocumentFormat;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.multipdf.PDFMergerUtility;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentCatalog;
import org.apache.pdfbox.pdmodel.PDDocumentNameDictionary;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.PageMode;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotation;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationFileAttachment;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem;
import org.springframework.stereotype.Component;

/**
 * A report's PDF with the person's documents after its last page, each one's own pages and a bookmark to its first: a
 * PDF as filed, a Word file as the converter lays it out, an image on a page of its own. What a PDF would run when
 * opened or clicked (its open action, scripts, form, embedded and attached files, its annotations' actions but a link's
 * address or page) is left behind. Everything is held in memory, which on Cloud
 * Run is where a temporary file would be too, so a few are bound at a time.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class ReportPdfBinder {

    static final int MOST_PAGES_PER_ATTACHMENT = 60;
    static final int MOST_ATTACHED_PAGES = 150;
    static final long MOST_ATTACHED_BYTES = 40L * 1024 * 1024;
    static final long MOST_PDF_BYTES = 64L * 1024 * 1024;
    static final String REPORT_BOOKMARK = "Confidential report";

    /** A scan at 600 dpi on A4 is 35 megapixels; anything larger is decoded for nobody's benefit. */
    private static final long MOST_IMAGE_PIXELS = 40_000_000L;
    private static final float IMAGE_MARGIN = 36f;
    private static final int BINDS_AT_ONCE = 2;
    private static final long WAIT_FOR_TURN_SECONDS = 10;
    private static final Set<COSName> NAVIGATION = Set.of(COSName.getPDFName("URI"), COSName.getPDFName("GoTo"));

    private final PdfConverter converter;
    private final Semaphore binds = new Semaphore(BINDS_AT_ONCE, true);

    /** One of the person's documents to append: its own bytes as filed, and the bookmark that opens it. */
    record PdfAttachment(UUID documentId, String bookmark, DocumentFormat format, Supplier<InputStream> content) {}

    /**
     * Refuses at Create what binding would refuse later: a PDF with a password or too many pages, an image too large
     * to decode. A Word file is laid out only when the PDF is made, so its pages are counted then. Answers the pages
     * this one adds, or zero where that is not known yet.
     */
    int pagesOf(UUID documentId, DocumentFormat format, Supplier<InputStream> content) {
        byte[] bytes = bytesOf(documentId, content, MOST_ATTACHED_BYTES);
        if (format == DocumentFormat.PNG || format == DocumentFormat.JPEG) {
            requireDecodable(documentId, bytes);
            return 1;
        }
        if (format != DocumentFormat.PDF) {
            return 0;
        }
        awaitTurn();
        try (PDDocument pdf = opened(documentId, bytes)) {
            return pdf.getNumberOfPages();
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        } finally {
            binds.release();
        }
    }

    /** A Word, ODT or RTF file: laid out by the converter when the PDF is made. */
    static boolean isConverted(DocumentFormat format) {
        return format != DocumentFormat.PDF && format != DocumentFormat.PNG && format != DocumentFormat.JPEG;
    }

    byte[] bind(byte[] reportPdf, List<PdfAttachment> attachments) {
        awaitTurn();
        List<PDDocument> appended = new ArrayList<>();
        try (PDDocument report = Loader.loadPDF(reportPdf)) {
            PDDocumentOutline outline = new PDDocumentOutline();
            bookmark(outline, REPORT_BOOKMARK, report.getPage(0));
            PDFMergerUtility merger = new PDFMergerUtility();
            long bytesLeft = MOST_ATTACHED_BYTES;
            int pagesLeft = MOST_ATTACHED_PAGES;
            for (PdfAttachment attachment : attachments) {
                byte[] bytes = bytesOf(attachment.documentId(), attachment.content(), bytesLeft);
                bytesLeft -= bytes.length;
                PDDocument part = pdfOf(attachment, bytes);
                appended.add(part);
                pagesLeft -= part.getNumberOfPages();
                if (pagesLeft < 0) {
                    throw ApiException.of(ErrorCode.CONFIDENTIAL_REPORT_PDF_TOO_LARGE);
                }
                leaveBehindWhatRuns(part);
                int first = report.getNumberOfPages();
                merger.appendDocument(report, part);
                bookmark(outline, attachment.bookmark(), report.getPage(first));
            }
            report.getDocumentCatalog().setDocumentOutline(outline);
            report.getDocumentCatalog().setPageMode(PageMode.USE_OUTLINES);
            ByteArrayOutputStream bound = new ByteArrayOutputStream(reportPdf.length);
            report.save(bound);
            if (bound.size() > MOST_PDF_BYTES) {
                throw ApiException.of(ErrorCode.CONFIDENTIAL_REPORT_PDF_TOO_LARGE);
            }
            return bound.toByteArray();
        } catch (IOException failure) {
            throw new UncheckedIOException("could not bind a confidential report's PDF", failure);
        } finally {
            appended.forEach(ReportPdfBinder::closeQuietly);
            binds.release();
        }
    }

    private PDDocument pdfOf(PdfAttachment attachment, byte[] bytes) throws IOException {
        return switch (attachment.format()) {
            case PDF -> pagesHeld(attachment.documentId(), opened(attachment.documentId(), bytes));
            case PNG, JPEG -> imagePage(attachment.documentId(), bytes);
            default -> pagesHeld(attachment.documentId(), opened(attachment.documentId(),
                    converted(attachment, bytes)));
        };
    }

    private byte[] converted(PdfAttachment attachment, byte[] bytes) {
        try {
            return converter.toPdf(new ByteArrayInputStream(bytes), attachment.format());
        } catch (ApiException refused) {
            if (refused.getCode() == ErrorCode.DOCUMENT_PDF_NOT_CONVERTIBLE
                    || refused.getCode() == ErrorCode.DOCUMENT_PDF_FORMAT_UNSUPPORTED) {
                throw naming(ErrorCode.CONFIDENTIAL_REPORT_ATTACHMENT_UNREADABLE, attachment.documentId());
            }
            throw refused;
        }
    }

    /** A password on the file, or only on what may be done with it: either way it cannot be appended as it is. */
    private static PDDocument opened(UUID documentId, byte[] bytes) {
        PDDocument pdf;
        try {
            pdf = Loader.loadPDF(bytes);
        } catch (InvalidPasswordException locked) {
            throw naming(ErrorCode.CONFIDENTIAL_REPORT_ATTACHMENT_PROTECTED, documentId);
        } catch (IOException unreadable) {
            throw naming(ErrorCode.CONFIDENTIAL_REPORT_ATTACHMENT_UNREADABLE, documentId);
        }
        if (pdf.isEncrypted()) {
            closeQuietly(pdf);
            throw naming(ErrorCode.CONFIDENTIAL_REPORT_ATTACHMENT_PROTECTED, documentId);
        }
        if (pdf.getNumberOfPages() > MOST_PAGES_PER_ATTACHMENT) {
            closeQuietly(pdf);
            throw naming(ErrorCode.CONFIDENTIAL_REPORT_ATTACHMENT_TOO_LONG, documentId);
        }
        return pdf;
    }

    private static PDDocument pagesHeld(UUID documentId, PDDocument pdf) {
        if (pdf.getNumberOfPages() == 0) {
            closeQuietly(pdf);
            throw naming(ErrorCode.CONFIDENTIAL_REPORT_ATTACHMENT_UNREADABLE, documentId);
        }
        return pdf;
    }

    /** On A4, turned to the image's own orientation, fitted inside the margins and never enlarged. */
    private static PDDocument imagePage(UUID documentId, byte[] bytes) throws IOException {
        requireDecodable(documentId, bytes);
        PDDocument document = new PDDocument();
        try {
            PDImageXObject image = PDImageXObject.createFromByteArray(document, bytes, "attachment");
            boolean landscape = image.getWidth() > image.getHeight();
            PDRectangle a4 = landscape ? new PDRectangle(PDRectangle.A4.getHeight(), PDRectangle.A4.getWidth())
                    : PDRectangle.A4;
            PDPage page = new PDPage(a4);
            document.addPage(page);
            float scale = Math.min(1f, Math.min((a4.getWidth() - 2 * IMAGE_MARGIN) / image.getWidth(),
                    (a4.getHeight() - 2 * IMAGE_MARGIN) / image.getHeight()));
            float width = image.getWidth() * scale;
            float height = image.getHeight() * scale;
            try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                content.drawImage(image, (a4.getWidth() - width) / 2, (a4.getHeight() - height) / 2, width, height);
            }
            return document;
        } catch (IOException | RuntimeException unreadable) {
            closeQuietly(document);
            throw naming(ErrorCode.CONFIDENTIAL_REPORT_ATTACHMENT_UNREADABLE, documentId);
        }
    }

    /** Reads the size from the header alone, so an image claiming a huge raster is refused before it is decoded. */
    private static void requireDecodable(UUID documentId, byte[] bytes) {
        try (ImageInputStream header = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            Iterator<ImageReader> readers = header == null ? null : ImageIO.getImageReaders(header);
            if (readers == null || !readers.hasNext()) {
                throw naming(ErrorCode.CONFIDENTIAL_REPORT_ATTACHMENT_UNREADABLE, documentId);
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(header, true, true);
                long pixels = (long) reader.getWidth(0) * reader.getHeight(0);
                if (pixels <= 0 || pixels > MOST_IMAGE_PIXELS) {
                    throw naming(ErrorCode.CONFIDENTIAL_REPORT_ATTACHMENT_UNREADABLE, documentId);
                }
            } finally {
                reader.dispose();
            }
        } catch (IOException unreadable) {
            throw naming(ErrorCode.CONFIDENTIAL_REPORT_ATTACHMENT_UNREADABLE, documentId);
        }
    }

    /**
     * Its pages are kept as they are; its own bookmarks would sit beside ours, so they go too. A form's fields still show
     * their values, drawn by their own appearance, once the form and its scripts are gone.
     */
    private static void leaveBehindWhatRuns(PDDocument part) throws IOException {
        PDDocumentCatalog catalog = part.getDocumentCatalog();
        catalog.getCOSObject().removeItem(COSName.OPEN_ACTION);
        catalog.getCOSObject().removeItem(COSName.AA);
        catalog.getCOSObject().removeItem(COSName.ACRO_FORM);
        catalog.setDocumentOutline(null);
        PDDocumentNameDictionary names = catalog.getNames();
        if (names != null) {
            names.getCOSObject().removeItem(COSName.JAVA_SCRIPT);
            names.getCOSObject().removeItem(COSName.EMBEDDED_FILES);
        }
        for (PDPage page : part.getPages()) {
            page.getCOSObject().removeItem(COSName.AA);
            List<PDAnnotation> kept = new ArrayList<>();
            for (PDAnnotation annotation : page.getAnnotations()) {
                if (annotation instanceof PDAnnotationFileAttachment) {
                    continue;
                }
                leaveBehindActions(annotation.getCOSObject());
                kept.add(annotation);
            }
            page.setAnnotations(kept);
        }
    }

    /** A widget's scripts may sit on the fields above it, so each parent loses its own too. */
    private static void leaveBehindActions(COSDictionary annotation) {
        COSDictionary next = annotation;
        for (int depth = 0; next != null && depth < 32; depth++) {
            next.removeItem(COSName.AA);
            if (next.getDictionaryObject(COSName.A) instanceof COSDictionary action
                    && !(NAVIGATION.contains(action.getCOSName(COSName.S)) && !action.containsKey(COSName.getPDFName("Next")))) {
                next.removeItem(COSName.A);
            }
            COSBase parent = next.getDictionaryObject(COSName.PARENT);
            next = parent instanceof COSDictionary dictionary ? dictionary : null;
        }
    }

    private static void bookmark(PDDocumentOutline outline, String title, PDPage page) {
        PDOutlineItem item = new PDOutlineItem();
        item.setTitle(title);
        item.setDestination(page);
        outline.addLast(item);
    }

    private static byte[] bytesOf(UUID documentId, Supplier<InputStream> content, long most) {
        byte[] bytes;
        try (InputStream source = content.get()) {
            bytes = source.readNBytes(Math.toIntExact(Math.min(most + 1, Integer.MAX_VALUE - 8)));
        } catch (IOException failure) {
            throw new UncheckedIOException("could not read a document to attach", failure);
        }
        if (bytes.length > most) {
            throw naming(ErrorCode.CONFIDENTIAL_REPORT_PDF_TOO_LARGE, documentId);
        }
        return bytes;
    }

    private void awaitTurn() {
        try {
            if (!binds.tryAcquire(WAIT_FOR_TURN_SECONDS, TimeUnit.SECONDS)) {
                throw new ApiException(ErrorCode.DOCUMENT_PDF_UNAVAILABLE,
                        "all " + BINDS_AT_ONCE + " report PDFs this instance binds at once are busy");
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new ApiException(ErrorCode.DOCUMENT_PDF_UNAVAILABLE, "interrupted waiting to bind a report's PDF");
        }
    }

    private static ApiException naming(ErrorCode code, UUID documentId) {
        return ApiException.withProperties(code, Map.of("documentId", documentId));
    }

    /** Its bytes were only ever in memory, so a failed close leaves nothing behind. */
    private static void closeQuietly(PDDocument document) {
        try {
            document.close();
        } catch (IOException failure) {
            log.debug("A PDF held in memory did not close cleanly", failure);
        }
    }
}
