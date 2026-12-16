package app.lightmove.api;

import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.pdf.service.PdfConverter;
import app.lightmove.api.core.pdf.service.UnconfiguredPdfConverter;
import app.lightmove.api.core.storage.constant.DocumentFormat;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * A converter that takes what Gotenberg takes, answers every document with a real one-page PDF, the same bytes for
 * each format, and remembers what it was handed, unless a test has told it to refuse the file or to stand in for a
 * deployment with none. The HTTP client's own contract is {@code GotenbergPdfConverterTest}'s.
 */
public class RecordingPdfConverter implements PdfConverter {

    private static final Set<DocumentFormat> CONVERTED = EnumSet.of(DocumentFormat.DOCX, DocumentFormat.DOC,
            DocumentFormat.ODT, DocumentFormat.RTF);

    private static final Map<DocumentFormat, byte[]> ANSWERS = new EnumMap<>(DocumentFormat.class);

    private final List<DocumentFormat> converted = new CopyOnWriteArrayList<>();
    private volatile byte[] lastSource;
    private volatile ErrorCode refusal;
    private volatile PdfConverter standIn;

    public static synchronized byte[] pdfOf(DocumentFormat format) {
        return ANSWERS.computeIfAbsent(format, any -> TestPdfs.pages(1)).clone();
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
        lastSource = null;
        converted.clear();
    }

    /** The last file converted, as it was handed over. */
    public byte[] lastSource() {
        return lastSource;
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
            lastSource = source.readAllBytes();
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
