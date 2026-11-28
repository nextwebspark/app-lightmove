package app.lightmove.api.core.pdf.service;

import app.lightmove.api.core.config.PdfConverterSettings;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.logging.service.CorrelationId;
import app.lightmove.api.core.storage.constant.DocumentFormat;
import com.google.auth.oauth2.IdTokenCredentials;
import com.google.auth.oauth2.IdTokenProvider;
import java.io.IOException;
import java.io.InputStream;
import java.net.http.HttpClient;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.http.client.MultipartBodyBuilder;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Our own Gotenberg service ({@code ops/pdf-converter}), with a cached Google ID token per call; not a paid vendor, so
 * no permit and no retry. The part is named {@code source.<format>}: the person's file name never leaves. The source
 * streams out as it is read; the PDF is held until it is checked, so this instance converts a few at a time.
 */
@Slf4j
public class GotenbergPdfConverter implements PdfConverter {

    private static final String CONVERT_PATH = "/forms/libreoffice/convert";
    private static final String TRACE_HEADER = "Gotenberg-Trace";
    private static final Set<DocumentFormat> CONVERTED = EnumSet.of(DocumentFormat.DOCX, DocumentFormat.DOC,
            DocumentFormat.ODT, DocumentFormat.RTF);

    /** Gotenberg's answers about the file itself; every other refusal is about the service, so worth a retry. */
    private static final Set<Integer> REFUSALS_OF_THE_FILE = Set.of(400, 413, 415, 422);
    private static final int BAD_REQUEST = 400;
    private static final byte[] PDF_SIGNATURE = {'%', 'P', 'D', 'F', '-'};

    private final PdfConverterSettings settings;
    private final IdTokenCredentials idTokens;
    private final RestClient client;
    private final Semaphore conversions;

    /** {@code idTokenProvider} is null where no audience is set: a local container takes no token. */
    public GotenbergPdfConverter(PdfConverterSettings settings, IdTokenProvider idTokenProvider) {
        this.settings = settings;
        this.idTokens = idTokenProvider == null ? null : IdTokenCredentials.newBuilder()
                .setIdTokenProvider(idTokenProvider)
                .setTargetAudience(settings.audience())
                .build();
        JdkClientHttpRequestFactory transport = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(settings.connectTimeout())
                .followRedirects(HttpClient.Redirect.NEVER)
                .build());
        transport.setReadTimeout(settings.readTimeout());
        this.client = RestClient.builder().baseUrl(settings.url()).requestFactory(transport).build();
        this.conversions = new Semaphore(settings.maxConcurrentConversions(), true);
    }

    @Override
    public boolean converts(DocumentFormat format) {
        return CONVERTED.contains(format);
    }

    @Override
    public byte[] toPdf(InputStream source, DocumentFormat format) {
        if (!converts(format)) {
            throw new ApiException(ErrorCode.DOCUMENT_PDF_FORMAT_UNSUPPORTED, "the converter takes no " + format);
        }
        MultipartBodyBuilder parts = new MultipartBodyBuilder();
        parts.part("files", new InputStreamResource(source))
                .filename("source." + format.name().toLowerCase(Locale.ROOT))
                .contentType(MediaType.parseMediaType(format.contentType()));
        awaitTurn();
        try {
            return client.post()
                    .uri(CONVERT_PATH)
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .accept(MediaType.APPLICATION_PDF)
                    .headers(this::authorise)
                    .header(TRACE_HEADER, CorrelationId.current())
                    .body(parts.build())
                    .exchange((request, response) -> pdfIn(response));
        } catch (RestClientException unanswered) {
            throw new ApiException(ErrorCode.DOCUMENT_PDF_UNAVAILABLE,
                    "the PDF converter did not answer: " + unanswered.getMessage());
        } finally {
            conversions.release();
        }
    }

    private void awaitTurn() {
        try {
            if (!conversions.tryAcquire(settings.connectTimeout().toMillis(), TimeUnit.MILLISECONDS)) {
                throw new ApiException(ErrorCode.DOCUMENT_PDF_UNAVAILABLE, "all "
                        + settings.maxConcurrentConversions() + " conversions this instance runs at once are busy");
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new ApiException(ErrorCode.DOCUMENT_PDF_UNAVAILABLE, "interrupted waiting to convert");
        }
    }

    private void authorise(HttpHeaders headers) {
        if (idTokens == null) {
            return;
        }
        try {
            idTokens.refreshIfExpired();
        } catch (IOException failure) {
            throw new ApiException(ErrorCode.DOCUMENT_PDF_UNAVAILABLE,
                    "no ID token for the PDF converter: " + failure.getMessage());
        }
        headers.setBearerAuth(idTokens.getIdToken().getTokenValue());
    }

    private byte[] pdfIn(ClientHttpResponse response) throws IOException {
        int status = response.getStatusCode().value();
        if (status < 200 || status >= 300) {
            if (status == BAD_REQUEST) {
                log.warn("The PDF converter answered 400, trace {}: a damaged file, or a form it no longer reads",
                        traceOf(response));
            }
            ErrorCode code = REFUSALS_OF_THE_FILE.contains(status)
                    ? ErrorCode.DOCUMENT_PDF_NOT_CONVERTIBLE : ErrorCode.DOCUMENT_PDF_UNAVAILABLE;
            throw new ApiException(code, "the PDF converter answered " + status);
        }
        long ceiling = settings.maxOutputSize().toBytes();
        if (response.getHeaders().getContentLength() > ceiling) {
            throw new ApiException(ErrorCode.DOCUMENT_PDF_NOT_CONVERTIBLE,
                    "the converted PDF is over " + settings.maxOutputSize());
        }
        byte[] pdf;
        try (InputStream body = response.getBody()) {
            pdf = body.readNBytes(Math.toIntExact(ceiling + 1));
        }
        if (pdf.length > ceiling) {
            throw new ApiException(ErrorCode.DOCUMENT_PDF_NOT_CONVERTIBLE,
                    "the converted PDF is over " + settings.maxOutputSize());
        }
        if (pdf.length < PDF_SIGNATURE.length
                || !Arrays.equals(pdf, 0, PDF_SIGNATURE.length, PDF_SIGNATURE, 0, PDF_SIGNATURE.length)) {
            throw new ApiException(ErrorCode.DOCUMENT_PDF_UNAVAILABLE, "the PDF converter answered " + status
                    + " with something other than a PDF");
        }
        return pdf;
    }

    private static String traceOf(ClientHttpResponse response) {
        String trace = response.getHeaders().getFirst(TRACE_HEADER);
        return trace == null ? CorrelationId.current() : trace;
    }
}
