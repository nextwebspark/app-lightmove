package app.lightmove.api;

import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.pdf.service.PdfConverter;
import app.lightmove.api.core.storage.constant.DocumentFormat;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * A converter that answers every document with a small PDF naming its format and remembers what it was handed, unless
 * a test has taken it down or told it to refuse the file. The HTTP client's own contract is
 * {@code GotenbergPdfConverterTest}'s.
 */
public class RecordingPdfConverter implements PdfConverter {

    private final List<DocumentFormat> converted = new CopyOnWriteArrayList<>();
    private volatile ErrorCode refusal;

    public static byte[] pdfOf(DocumentFormat format) {
        return ("%PDF-1.7\nconverted from " + format.name()).getBytes(StandardCharsets.US_ASCII);
    }

    /** Every call is refused with {@code code}, as the real one is when the service is down or the file is not readable. */
    public void refuseWith(ErrorCode code) {
        refusal = code;
    }

    public void reset() {
        refusal = null;
        converted.clear();
    }

    public List<DocumentFormat> converted() {
        return List.copyOf(converted);
    }

    @Override
    public byte[] toPdf(byte[] source, DocumentFormat format) {
        if (refusal != null) {
            throw ApiException.of(refusal);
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
