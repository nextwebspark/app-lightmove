package app.lightmove.api.core.pdf.service;

import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.storage.constant.DocumentFormat;

/** A deployment with no converter: it boots, and every PDF asked of it is refused as unavailable. */
public class UnconfiguredPdfConverter implements PdfConverter {

    @Override
    public byte[] toPdf(byte[] source, DocumentFormat format) {
        throw new ApiException(ErrorCode.DOCUMENT_PDF_UNAVAILABLE, "no PDF converter is configured");
    }
}
