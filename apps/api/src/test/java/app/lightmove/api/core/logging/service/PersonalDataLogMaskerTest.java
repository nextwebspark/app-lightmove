package app.lightmove.api.core.logging.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.joran.JoranConfigurator;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.LoggingEvent;
import ch.qos.logback.core.ConsoleAppender;
import java.lang.reflect.Constructor;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;
import net.logstash.logback.composite.loggingevent.LoggingEventJsonProviders;
import net.logstash.logback.composite.loggingevent.LoggingEventPatternJsonProvider;
import net.logstash.logback.composite.loggingevent.MessageJsonProvider;
import net.logstash.logback.composite.loggingevent.StackTraceJsonProvider;
import net.logstash.logback.encoder.LoggingEventCompositeJsonEncoder;
import net.logstash.logback.mask.MaskingJsonGeneratorDecorator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.logging.LoggingInitializationContext;
import org.springframework.mock.env.MockEnvironment;

class PersonalDataLogMaskerTest {

    private static final String UUID = "550e8400-e29b-41d4-a716-446655440000";

    @Test
    @DisplayName("an address, a LinkedIn profile and a dialled phone are taken out")
    void masksContacts() {
        assertThat(PersonalDataLogMasker.redact(
                "Resend refused jane.doe@firm.com; profile https://www.linkedin.com/in/jane-doe-12ab/ mobile +971 50 123 4567"))
                .isEqualTo("Resend refused [email removed]; profile [profile removed] mobile [phone removed]");
    }

    @ParameterizedTest
    @ValueSource(strings = {"mobile +971 50 123 4567 2026 retries", "call +971501234567 12345 retries"})
    @DisplayName("a dialled phone followed by a year or a count is still taken out")
    void masksPhoneFollowedByNumber(String line) {
        assertThat(PersonalDataLogMasker.redact(line)).doesNotContain("971").contains("[phone removed]");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "GET /people?url=https%3A%2F%2Fwww.linkedin.com%2Fin%2Fjane-doe&page=1",
            "next=%2Fae.linkedin.com%2Fin%2Fjane-doe",
            "legacy http://linkedin.com/pub/jane-doe/12/345/678",
            "seen at LINKEDIN.COM/IN/Jane-Doe"})
    @DisplayName("a percent-encoded, legacy or upper-case profile link is taken out")
    void masksOtherProfileLinkForms(String line) {
        assertThat(PersonalDataLogMasker.redact(line)).doesNotContainIgnoringCase("jane-doe").contains("[profile removed]");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "[NOT_FOUND] GET /api/v1/privacy/links/Qk3x_9-aZ → 404",
            "[VALIDATION_FAILED] POST /api/v1/privacy/links/Qk3x_9-aZ/consents → 400 on [answers]",
            "[NOT_FOUND] GET https://app.uncava.com/api/v1/email-images/Qk3x_9-aZ?v=2 → 404",
            "Resend refused the notice: <a href=\"https://app.uncava.com/privacy/Qk3x_9-aZ\">Manage</a>",
            "page link http://localhost:5173/privacy/Qk3x_9-aZ"})
    @DisplayName("a privacy link's or an email picture's token is taken out of its path")
    void masksPathTokens(String line) {
        assertThat(PersonalDataLogMasker.redact(line)).doesNotContain("Qk3x_9-aZ").contains("/[token removed]");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "[NOT_FOUND] GET /api/v1/people/" + UUID + "/privacy → 404",
            "[NOT_FOUND] GET https://app.uncava.com/api/v1/people/" + UUID + "/privacy/notices → 404"})
    @DisplayName("an id in another privacy path is left as it is")
    void leavesOtherPathsAlone(String line) {
        assertThat(PersonalDataLogMasker.redact(line)).isEqualTo(line);
    }

    @ParameterizedTest
    @ValueSource(strings = {"@", "linkedin.com/", "+", "/api/v1/privacy/links/", "/privacy/"})
    @DisplayName("a long run of word characters is read in linear time")
    void longRunIsLinear(String trailer) {
        String line = "a".repeat(50_000) + " " + "b".repeat(50_000) + trailer;

        assertTimeoutPreemptively(Duration.ofSeconds(1), () -> PersonalDataLogMasker.redact(line));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Recording " + UUID + " could not be read",
            "Claimed at 1762817400000 after 45210 ms",
            "Package of AED 1,200,000 kept",
            "Bright Data people search at acme-holdings matched 12",
            "Stripe refused (request req_9X81726354)"})
    @DisplayName("ids, timestamps, money and company slugs are left as they are")
    void leavesIdsAlone(String line) {
        assertThat(PersonalDataLogMasker.redact(line)).isEqualTo(line);
    }

    @Test
    @DisplayName("the deployed encoder masks the message and the stack trace, and leaves the MDC's ids alone")
    void encoderMasksMessageAndStackTrace() {
        LoggerContext context = new LoggerContext();
        LoggingEventCompositeJsonEncoder encoder = deployedLikeEncoder(context);
        LoggingEvent event = new LoggingEvent(getClass().getName(), context.getLogger("test"), Level.ERROR,
                "Failed to send to {} for recording {}",
                new IllegalStateException("Mail API said: no mailbox for jane.doe@firm.com"),
                new Object[] {"sara@firm.com", UUID});
        event.setMDCPropertyMap(Map.of("correlationId", "446655440000"));

        String line = new String(encoder.encode(event), StandardCharsets.UTF_8);

        assertThat(line).doesNotContain("jane.doe@firm.com").doesNotContain("sara@firm.com")
                .contains("Failed to send to [email removed] for recording " + UUID)
                .contains("no mailbox for [email removed]")
                .contains("\"correlationId\":\"446655440000\"");
    }

    @Test
    @DisplayName("logback-spring.xml, read with no profile as deployed, masks through its JSON appender")
    void deployedConfigurationMasks() throws Exception {
        LoggerContext context = new LoggerContext();
        JoranConfigurator configurator = springBootConfigurator();
        configurator.setContext(context);
        configurator.doConfigure(Path.of("src", "main", "resources", "logback-spring.xml").toUri().toURL());
        @SuppressWarnings("unchecked")
        ConsoleAppender<ILoggingEvent> json =
                (ConsoleAppender<ILoggingEvent>) context.getLogger(Logger.ROOT_LOGGER_NAME).getAppender("JSON");
        LoggingEvent event = new LoggingEvent(getClass().getName(), context.getLogger("test"), Level.WARN,
                "Mail API refused {}", null, new Object[] {"jane.doe@firm.com"});

        LoggingEvent refusedLink = new LoggingEvent(getClass().getName(), context.getLogger("test"), Level.INFO,
                "[{}] {} {} → {}", null, new Object[] {"NOT_FOUND", "GET", "/api/v1/privacy/links/Qk3x_9-aZ", 404});

        String line = new String(json.getEncoder().encode(event), StandardCharsets.UTF_8);
        String linkLine = new String(json.getEncoder().encode(refusedLink), StandardCharsets.UTF_8);

        assertThat(line).contains("Mail API refused [email removed]").doesNotContain("jane.doe@firm.com");
        assertThat(linkLine).contains("GET /api/v1/privacy/links/[token removed]").doesNotContain("Qk3x_9-aZ");
    }

    /** Boot's own configurator, which reads {@code <springProfile>}; package-private, so reached by reflection. */
    private static JoranConfigurator springBootConfigurator() throws ReflectiveOperationException {
        Constructor<?> constructor = Class.forName("org.springframework.boot.logging.logback.SpringBootJoranConfigurator")
                .getDeclaredConstructor(LoggingInitializationContext.class);
        constructor.setAccessible(true);
        return (JoranConfigurator) constructor.newInstance(new LoggingInitializationContext(new MockEnvironment()));
    }

    private static LoggingEventCompositeJsonEncoder deployedLikeEncoder(LoggerContext context) {
        LoggingEventJsonProviders providers = new LoggingEventJsonProviders();
        LoggingEventPatternJsonProvider pattern = new LoggingEventPatternJsonProvider();
        pattern.setPattern("{\"correlationId\": \"%mdc{correlationId}\"}");
        providers.addPattern(pattern);
        providers.addMessage(new MessageJsonProvider());
        providers.addStackTrace(new StackTraceJsonProvider());

        MaskingJsonGeneratorDecorator masking = new MaskingJsonGeneratorDecorator();
        masking.addValueMasker(new PersonalDataLogMasker());
        masking.start();

        LoggingEventCompositeJsonEncoder encoder = new LoggingEventCompositeJsonEncoder();
        encoder.setContext(context);
        encoder.setProviders(providers);
        encoder.setJsonGeneratorDecorator(masking);
        encoder.start();
        return encoder;
    }
}
