package app.lightmove.api.core.pdf.service;

import app.lightmove.api.core.storage.constant.DocumentFormat;
import java.io.InputStream;

/**
 * Turns an office document into a PDF: its bytes and its format in, the PDF's bytes out, nothing kept on either side.
 * A person's document converts through it on the way out; a report renders through the same call.
 */
public interface PdfConverter {

    /** Whether {@link #toPdf} takes this format here; where no converter is configured, none. */
    boolean converts(DocumentFormat format);

    /**
     * Streams {@code source} to the converter as it reads it, and leaves closing it to the caller. Refused as
     * {@code DOCUMENT_PDF_UNAVAILABLE} when the converter cannot answer now, which is worth another try, as
     * {@code DOCUMENT_PDF_NOT_CONVERTIBLE} when it cannot make this file a PDF (password-protected, damaged or too
     * large), and as {@code DOCUMENT_PDF_FORMAT_UNSUPPORTED} for a format it does not convert.
     */
    byte[] toPdf(InputStream source, DocumentFormat format);
}
