package app.lightmove.api.core.pdf.service;

import app.lightmove.api.core.storage.constant.DocumentFormat;

/**
 * Turns an office document into a PDF: its bytes and its format in, the PDF's bytes out, nothing kept on either side.
 * A person's document converts through it on the way out; a report renders through the same call.
 */
public interface PdfConverter {

    /** A Word, ODT or RTF file; a PDF needs no converting, and an image or plain text is not converted at all. */
    static boolean converts(DocumentFormat format) {
        return format == DocumentFormat.DOCX || format == DocumentFormat.DOC || format == DocumentFormat.ODT
                || format == DocumentFormat.RTF;
    }

    /**
     * Refused as {@code DOCUMENT_PDF_UNAVAILABLE} when the converter cannot answer now, which is worth another try, and as
     * {@code DOCUMENT_PDF_NOT_CONVERTIBLE} when it cannot make this file a PDF: password-protected, damaged or too large.
     */
    byte[] toPdf(byte[] source, DocumentFormat format);
}
