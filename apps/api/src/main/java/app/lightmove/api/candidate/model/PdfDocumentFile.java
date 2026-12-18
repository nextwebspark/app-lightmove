package app.lightmove.api.candidate.model;

import java.io.InputStream;
import java.util.function.Supplier;
import org.springframework.modulith.NamedInterface;

/** A version on its way out as a PDF: its name ending {@code .pdf}, its size, and its bytes, opened as they are sent. */
@NamedInterface(name = "api", propagate = false)
public record PdfDocumentFile(String fileName, long sizeBytes, Supplier<InputStream> content) {}
