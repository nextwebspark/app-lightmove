package app.lightmove.api;

import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.pdf.service.PdfConverter;
import app.lightmove.api.core.pdf.service.UnconfiguredPdfConverter;
import app.lightmove.api.core.storage.constant.DocumentFormat;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * A converter that takes what Gotenberg takes, answers every document with a small PDF naming its format and remembers
 * what it was handed, unless a test has told it to refuse the file or to stand in for a deployment with none. The HTTP
 * client's own contract is {@code GotenbergPdfConverterTest}'s.
 */
public class RecordingPdfConverter implements PdfConverter {

    private static final Set<DocumentFormat> CONVERTED = EnumSet.of(DocumentFormat.DOCX, DocumentFormat.DOC,
            DocumentFormat.ODT, DocumentFormat.RTF);

    private final List<DocumentFormat> converted = new CopyOnWriteArrayList<>();
    private volatile ErrorCode refusal;
    private volatile PdfConverter standIn;

    public static byte[] pdfOf(DocumentFormat format) {
        return ("%PDF-1.7\nconverted from " + format.name()).getBytes(StandardCharsets.US_ASCII);
    }

    /** Every call is refused with {@code code}, as the real one is when the service is down or the file is not readable. */
    public void refuseWith(ErrorCode code) {
        refusal = code;
    }

    /** Answers as the deployment with no converter does, through the real {@link UnconfiguredPdfConverter}. */
    public void unconfigure() {
        standIn = new UnconfiguredPdfConverter();
    }

    public void reset() {
        refusal = null;
        standIn = null;
        converted.clear();
    }

    public List<DocumentFormat> converted() {
        return List.copyOf(converted);
    }

    @Override
    public boolean converts(DocumentFormat format) {
        PdfConverter unconfigured = standIn;
        return unconfigured == null ? CONVERTED.contains(format) : unconfigured.converts(format);
    }

    @Override
    public byte[] toPdf(InputStream source, DocumentFormat format) {
        PdfConverter unconfigured = standIn;
        if (unconfigured != null) {
            return unconfigured.toPdf(source, format);
        }
        if (refusal != null) {
            throw ApiException.of(refusal);
        }
        try {
            source.transferTo(OutputStream.nullOutputStream());
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
        converted.add(format);
        return pdfOf(format);
    }

    @TestConfiguration(proxyBeanMethods = false)
    public static class Config {

        @Bean
        @Primary
        public RecordingPdfConverter recordingPdfConverter() {
            return new RecordingPdfConverter();
        }
    }
}
