package app.lightmove.api.core.pdf.service;

import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.storage.constant.DocumentFormat;
import java.io.InputStream;

/** A deployment with no converter: it boots, offers no format as a PDF, and refuses any asked of it as unavailable. */
public class UnconfiguredPdfConverter implements PdfConverter {

    @Override
    public boolean converts(DocumentFormat format) {
        return false;
    }

    @Override
    public byte[] toPdf(InputStream source, DocumentFormat format) {
        throw new ApiException(ErrorCode.DOCUMENT_PDF_UNAVAILABLE, "no PDF converter is configured");
    }
}
