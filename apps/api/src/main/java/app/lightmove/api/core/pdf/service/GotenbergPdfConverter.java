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
import java.util.Locale;
import java.util.Set;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.http.client.MultipartBodyBuilder;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Our own Gotenberg service ({@code ops/pdf-converter}), with a cached Google ID token per call; not a paid vendor, so
 * no permit and no retry. The part is named {@code source.<format>}: the person's file name never leaves.
 */
public class GotenbergPdfConverter implements PdfConverter {

    private static final String CONVERT_PATH = "/forms/libreoffice/convert";
    private static final String TRACE_HEADER = "Gotenberg-Trace";

    /** Gotenberg's answers about the file itself; every other refusal is about the service, so worth a retry. */
    private static final Set<Integer> REFUSALS_OF_THE_FILE = Set.of(400, 413, 415, 422);
    private static final byte[] PDF_SIGNATURE = {'%', 'P', 'D', 'F', '-'};

    private final PdfConverterSettings settings;
    private final IdTokenCredentials idTokens;
    private final RestClient client;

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
    }

    @Override
    public byte[] toPdf(byte[] source, DocumentFormat format) {
        if (!PdfConverter.converts(format)) {
            throw new ApiException(ErrorCode.DOCUMENT_PDF_FORMAT_UNSUPPORTED, "the converter takes no " + format);
        }
        if (source.length > settings.maxInputSize().toBytes()) {
            throw new ApiException(ErrorCode.DOCUMENT_PDF_NOT_CONVERTIBLE,
                    "a source of " + source.length + " bytes is over " + settings.maxInputSize());
        }
        MultipartBodyBuilder parts = new MultipartBodyBuilder();
        parts.part("files", new ByteArrayResource(source))
                .filename("source." + format.name().toLowerCase(Locale.ROOT))
                .contentType(MediaType.parseMediaType(format.contentType()));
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
            ErrorCode code = REFUSALS_OF_THE_FILE.contains(status)
                    ? ErrorCode.DOCUMENT_PDF_NOT_CONVERTIBLE : ErrorCode.DOCUMENT_PDF_UNAVAILABLE;
            throw new ApiException(code, "the PDF converter answered " + status);
        }
        long ceiling = settings.maxOutputSize().toBytes();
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
}
