package app.lightmove.api.core.pdf.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import app.lightmove.api.core.config.PdfConverterSettings;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.logging.service.CorrelationId;
import app.lightmove.api.core.storage.constant.DocumentFormat;
import com.google.auth.oauth2.IdToken;
import com.google.auth.oauth2.IdTokenProvider;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.util.unit.DataSize;

class GotenbergPdfConverterTest {

    private static final byte[] PDF = "%PDF-1.7\nconverted".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] DOCX = {0x50, 0x4B, 0x03, 0x04, 0x14, 0x00, 0x06, 0x00, 0x42};
    private static final String AUDIENCE = "https://pdf-converter-abc123-ew.a.run.app";

    private final List<Received> received = new CopyOnWriteArrayList<>();
    private volatile int answerStatus = 200;
    private volatile byte[] answerBody = PDF;
    private volatile Duration answerDelay = Duration.ZERO;
    private HttpServer server;

    @BeforeEach
    void startConverter() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", this::answer);
        server.start();
    }

    @AfterEach
    void stopConverter() {
        server.stop(0);
        MDC.remove(CorrelationId.MDC_KEY);
    }

    @Test
    @DisplayName("a document goes as one part named for its format, with the request's trace and no token")
    void aDocumentIsPostedAsOnePart() {
        MDC.put(CorrelationId.MDC_KEY, "req-7f3a");

        byte[] pdf = converter(null).toPdf(docx(), DocumentFormat.DOCX);

        assertThat(pdf).isEqualTo(PDF);
        Received request = received.getFirst();
        assertThat(request.method()).isEqualTo("POST");
        assertThat(request.path()).isEqualTo("/forms/libreoffice/convert");
        assertThat(request.headers().getFirst("Content-Type")).startsWith("multipart/form-data");
        assertThat(request.headers().getFirst("Gotenberg-Trace")).isEqualTo("req-7f3a");
        assertThat(request.headers().containsKey("Authorization")).isFalse();
        String body = new String(request.body(), StandardCharsets.ISO_8859_1);
        assertThat(body)
                .contains("name=\"files\"; filename=\"source.docx\"")
                .contains("Content-Type: " + DocumentFormat.DOCX.contentType())
                .contains(new String(DOCX, StandardCharsets.ISO_8859_1));
    }

    @Test
    @DisplayName("with an audience, every call carries an ID token for it, minted once while it is fresh")
    void anAudienceSendsAnIdToken() {
        MintedIdTokens tokens = new MintedIdTokens();
        GotenbergPdfConverter converter = converter(tokens);

        converter.toPdf(docx(), DocumentFormat.DOCX);
        converter.toPdf(docx(), DocumentFormat.ODT);

        assertThat(tokens.audiences).containsExactly(AUDIENCE);
        assertThat(received).hasSize(2).allSatisfy(request -> assertThat(request.headers().getFirst("Authorization"))
                .isEqualTo("Bearer " + MintedIdTokens.jwtFor(AUDIENCE)));
    }

    @Test
    @DisplayName("an ID token that cannot be minted is unavailable, and nothing is sent")
    void anUnmintableTokenSendsNothing() {
        IdTokenProvider broken = (audience, options) -> {
            throw new IOException("metadata server unreachable");
        };

        assertRefusedWith(() -> converter(broken).toPdf(docx(), DocumentFormat.DOCX),
                ErrorCode.DOCUMENT_PDF_UNAVAILABLE);
        assertThat(received).isEmpty();
    }

    @Test
    @DisplayName("a converter slower than the read timeout is unavailable")
    void aSlowConverterIsUnavailable() {
        answerDelay = Duration.ofSeconds(2);
        GotenbergPdfConverter converter = new GotenbergPdfConverter(settings(null, Duration.ofMillis(250),
                DataSize.ofMegabytes(1)), null);

        assertRefusedWith(() -> converter.toPdf(docx(), DocumentFormat.DOCX), ErrorCode.DOCUMENT_PDF_UNAVAILABLE);
    }

    @Test
    @DisplayName("a converter nobody is listening on is unavailable")
    void anAbsentConverterIsUnavailable() throws IOException {
        int closedPort;
        try (ServerSocket socket = new ServerSocket(0)) {
            closedPort = socket.getLocalPort();
        }
        GotenbergPdfConverter converter = new GotenbergPdfConverter(new PdfConverterSettings(
                "http://127.0.0.1:" + closedPort, null, Duration.ofSeconds(1), Duration.ofSeconds(1),
                DataSize.ofMegabytes(1), 4), null);

        assertRefusedWith(() -> converter.toPdf(docx(), DocumentFormat.DOCX), ErrorCode.DOCUMENT_PDF_UNAVAILABLE);
    }

    @Test
    @DisplayName("a server error, a refused token, a missing route or a full queue is unavailable, worth a retry")
    void serviceRefusalsAreUnavailable() {
        for (int status : List.of(500, 502, 503, 401, 403, 404, 429)) {
            answerStatus = status;
            answerBody = "LibreOffice is busy".getBytes(StandardCharsets.US_ASCII);

            assertRefusedWith(() -> converter(null).toPdf(docx(), DocumentFormat.DOCX),
                    ErrorCode.DOCUMENT_PDF_UNAVAILABLE);
        }
    }

    @Test
    @DisplayName("a refusal of the file itself, such as a password or a damaged document, is not convertible")
    void fileRefusalsAreNotConvertible() {
        for (int status : List.of(400, 413)) {
            answerStatus = status;
            answerBody = "a password may be required".getBytes(StandardCharsets.US_ASCII);

            assertRefusedWith(() -> converter(null).toPdf(docx(), DocumentFormat.DOCX),
                    ErrorCode.DOCUMENT_PDF_NOT_CONVERTIBLE);
        }
    }

    @Test
    @DisplayName("an answer that is not a PDF is unavailable, and a PDF past the output limit is not convertible")
    void answersAreCheckedBeforeTheyAreTrusted() {
        answerBody = "<html>gateway</html>".getBytes(StandardCharsets.US_ASCII);
        assertRefusedWith(() -> converter(null).toPdf(docx(), DocumentFormat.DOCX), ErrorCode.DOCUMENT_PDF_UNAVAILABLE);

        answerBody = ("%PDF-1.7\n" + "x".repeat(2048)).getBytes(StandardCharsets.US_ASCII);
        GotenbergPdfConverter small = new GotenbergPdfConverter(settings(null, Duration.ofSeconds(5),
                DataSize.ofKilobytes(1)), null);
        assertRefusedWith(() -> small.toPdf(docx(), DocumentFormat.DOCX), ErrorCode.DOCUMENT_PDF_NOT_CONVERTIBLE);
    }

    @Test
    @DisplayName("it converts Word, ODT and RTF, and refuses any other format before a call")
    void itConvertsOfficeFormatsOnly() {
        GotenbergPdfConverter converter = converter(null);

        assertThat(DocumentFormat.values()).filteredOn(converter::converts).containsExactlyInAnyOrder(
                DocumentFormat.DOCX, DocumentFormat.DOC, DocumentFormat.ODT, DocumentFormat.RTF);
        assertRefusedWith(() -> converter.toPdf(new ByteArrayInputStream(new byte[] {(byte) 0x89, 'P', 'N', 'G'}),
                DocumentFormat.PNG), ErrorCode.DOCUMENT_PDF_FORMAT_UNSUPPORTED);
        assertRefusedWith(() -> converter.toPdf(docx(), DocumentFormat.PDF), ErrorCode.DOCUMENT_PDF_FORMAT_UNSUPPORTED);
        assertThat(received).isEmpty();
    }

    @Test
    @DisplayName("past its conversions at once, a call waits out the connect timeout and is unavailable, unsent")
    void conversionsAtOnceAreBounded() throws Exception {
        answerDelay = Duration.ofSeconds(2);
        GotenbergPdfConverter converter = new GotenbergPdfConverter(new PdfConverterSettings(
                "http://127.0.0.1:" + server.getAddress().getPort(), null, Duration.ofMillis(250),
                Duration.ofSeconds(5), DataSize.ofMegabytes(1), 1), null);

        CompletableFuture<byte[]> first = CompletableFuture.supplyAsync(
                () -> converter.toPdf(docx(), DocumentFormat.DOCX));
        Instant deadline = Instant.now().plusSeconds(5);
        while (received.isEmpty() && Instant.now().isBefore(deadline)) {
            Thread.onSpinWait();
        }
        assertThat(received).hasSize(1);
        assertRefusedWith(() -> converter.toPdf(docx(), DocumentFormat.DOCX), ErrorCode.DOCUMENT_PDF_UNAVAILABLE);

        assertThat(first.get(5, TimeUnit.SECONDS)).isEqualTo(PDF);
        answerDelay = Duration.ZERO;
        assertThat(converter.toPdf(docx(), DocumentFormat.DOCX)).isEqualTo(PDF);
        assertThat(received).hasSize(2);
    }

    private GotenbergPdfConverter converter(IdTokenProvider idTokens) {
        return new GotenbergPdfConverter(settings(idTokens == null ? null : AUDIENCE, Duration.ofSeconds(5),
                DataSize.ofMegabytes(1)), idTokens);
    }

    private PdfConverterSettings settings(String audience, Duration readTimeout, DataSize maxOutputSize) {
        return new PdfConverterSettings("http://127.0.0.1:" + server.getAddress().getPort(), audience,
                Duration.ofSeconds(2), readTimeout, maxOutputSize, 4);
    }

    private static InputStream docx() {
        return new ByteArrayInputStream(DOCX);
    }

    private void answer(HttpExchange exchange) throws IOException {
        received.add(new Received(exchange.getRequestMethod(), exchange.getRequestURI().getPath(),
                exchange.getRequestHeaders(), exchange.getRequestBody().readAllBytes()));
        try {
            Thread.sleep(answerDelay.toMillis());
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
        byte[] body = answerBody;
        exchange.sendResponseHeaders(answerStatus, body.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(body);
        }
    }

    private static void assertRefusedWith(Runnable call, ErrorCode code) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(ApiException.class,
                refused -> assertThat(refused.getCode()).isEqualTo(code));
    }

    private record Received(String method, String path, Headers headers, byte[] body) {}

    /** Mints an unsigned token far from expiry, where the metadata server would mint a signed one. */
    private static final class MintedIdTokens implements IdTokenProvider {

        private final List<String> audiences = new CopyOnWriteArrayList<>();

        static String jwtFor(String audience) {
            Base64.Encoder base64 = Base64.getUrlEncoder().withoutPadding();
            String header = base64.encodeToString("{\"alg\":\"RS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
            String payload = base64.encodeToString(("{\"aud\":\"" + audience + "\",\"exp\":"
                    + Instant.parse("2099-01-01T00:00:00Z").getEpochSecond() + "}").getBytes(StandardCharsets.UTF_8));
            return header + "." + payload + "." + base64.encodeToString("signature".getBytes(StandardCharsets.UTF_8));
        }

        @Override
        public IdToken idTokenWithAudience(String targetAudience, List<Option> options) throws IOException {
            audiences.add(targetAudience);
            return IdToken.create(jwtFor(targetAudience));
        }
    }
}
