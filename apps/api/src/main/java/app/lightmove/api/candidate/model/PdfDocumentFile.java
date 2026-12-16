package app.lightmove.api.candidate.model;

import java.io.InputStream;
import java.util.function.Supplier;

/** A version on its way out as a PDF: its name ending {@code .pdf}, its size, and its bytes, opened as they are sent. */
public record PdfDocumentFile(String fileName, long sizeBytes, Supplier<InputStream> content) {}
