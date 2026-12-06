package app.lightmove.api.candidate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.lightmove.api.FixtureJdbc;
import app.lightmove.api.FlowTestSupport;
import app.lightmove.api.IntegrationTest;
import app.lightmove.api.candidate.service.ConsentExpiryScanner;
import app.lightmove.api.core.email.model.EmailMessage;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;

/** #1477: the firm's own words for the consent renewal email, inside a frame it cannot change. */
@IntegrationTest
class PrivacyEmailTemplateIntegrationTest extends FlowTestSupport {

    private static final String URL = "/api/v1/workspace/privacy-email-templates/consent_renewal";
    private static final String CONSENT_MODE = """
            {"controllerName":"Meridian Search Partners FZ-LLC","privacyContactEmail":"privacy@meridian.example",
             "noticeUrl":"https://meridian.example/privacy","defaultLawfulBasis":"legitimate_interest",
             "privacyMode":"consent","keepOnFile":true,"keepOnFileMonths":24}""";

    @Autowired @FixtureJdbc JdbcTemplate db;
    @Autowired ConsentExpiryScanner scanner;

    private String admin;
    private String workspace;
    private String person;

    @BeforeEach
    void setUp() throws Exception {
        String address = "leila@" + domain;
        workspace = createWorkspace(verifiedUser("Leila Haddad", address), "Wording Firm");
        admin = login(address);
        call(put("/api/v1/workspace/candidate-privacy"), CONSENT_MODE).andExpect(status().isOk());
        String clientId = body(call(post("/api/v1/clients"), "{\"customName\":\"Group Finance\"}").andReturn())
                .get("id").asText();
        String position = body(call(post("/api/v1/projects"), """
                {"clientId":"%s","positionTitle":"Chief Financial Officer"}""".formatted(clientId))
                .andExpect(status().isCreated()).andReturn()).get("id").asText();
        person = body(call(post("/api/v1/projects/" + position + "/candidates"), """
                {"fullName":"Noor Haddad","linkedinUrl":"https://www.linkedin.com/in/noor-haddad/",
                 "emails":[{"value":"noor@example.com"}]}""").andExpect(status().isCreated()).andReturn())
                .get("personId").asText();
    }

    @Test
    @DisplayName("Uncava's words until the firm writes its own; a variable it cannot fill is refused; reset goes back")
    void editAndReset() throws Exception {
        JsonNode initial = body(call(get(URL), null).andExpect(status().isOk()).andReturn());
        assertThat(initial.get("custom").asBoolean()).isFalse();
        assertThat(initial.get("subject").asText()).isEqualTo("Your consent to keep your details ends on {{endsOn}}");
        assertThat(initial.get("variables").toString()).contains("firstName", "firmName", "agreedOn", "endsOn", "months");

        assertThat(body(call(put(URL), """
                {"subject":"Hello {{consultant}}","body":"Dear {{firstName}},"}""")
                .andExpect(status().isBadRequest()).andReturn()).get("fieldErrors").has("subject")).isTrue();
        assertThat(body(call(put(URL), """
                {"subject":"Hello","body":"Dear {{first_name}}, {{ agreed-on }}"}""")
                .andExpect(status().isBadRequest()).andReturn()).get("fieldErrors").has("body")).isTrue();
        assertThat(body(call(put(URL), """
                {"subject":"Hello\\r\\nBcc: someone@example.com","body":"Dear {{firstName}},"}""")
                .andExpect(status().isBadRequest()).andReturn()).get("fieldErrors").has("subject")).isTrue();

        JsonNode saved = body(call(put(URL), """
                {"subject":"Shall we keep your details, {{firstName}}?",
                 "body":"Dear {{firstName}},\\n\\nYour consent with {{firmName}} ends on {{endsOn}}."}""")
                .andExpect(status().isOk()).andReturn());
        assertThat(saved.get("custom").asBoolean()).isTrue();
        assertThat(saved.get("updatedByName").asText()).isEqualTo("Leila Haddad");
        assertThat(db.queryForList("select metadata ->> 'changed' from app_lm_audit_event where workspace_id = ?::uuid"
                + " and metadata ->> 'section' = 'privacyEmailTemplate'", String.class, UUID.fromString(workspace)))
                .containsExactly("edited");

        JsonNode reset = body(call(delete(URL), null).andExpect(status().isOk()).andReturn());
        assertThat(reset.get("custom").asBoolean()).isFalse();
        assertThat(body(call(get("/api/v1/workspace/privacy-email-templates/welcome"), null)
                .andExpect(status().isBadRequest()).andReturn()).get("code").asText()).isEqualTo("VALIDATION_FAILED");
    }

    @Test
    @DisplayName("a renewal goes out in the firm's words, filled and escaped, with the answer button and notice line kept")
    void renewalUsesTheFirmsWords() throws Exception {
        call(put(URL), """
                {"subject":"Shall we keep your details, {{firstName}}?",
                 "body":"Dear {{firstName}},\\n\\n<b>{{firmName}}</b> would keep your details until {{endsOn}}."}""")
                .andExpect(status().isOk());
        call(post("/api/v1/candidates/" + person + "/consents/recorded"), """
                {"purpose":"keep_on_file","answer":"given","answeredOn":"%s","channel":"phone"}""".formatted(
                java.time.LocalDate.now(java.time.ZoneOffset.UTC).minusDays(1))).andExpect(status().isOk());
        db.update("update app_lm_person_consent set valid_until = now() + interval '10 days' where person_id = ?::uuid",
                UUID.fromString(person));

        email.clear();
        scanner.scanAt(Instant.now());
        EmailMessage renewal = Awaitility.await().atMost(Duration.ofSeconds(10))
                .until(() -> email.sent().stream().filter(message -> "noor@example.com".equals(message.to()))
                        .findFirst(), Optional::isPresent).orElseThrow();
        assertThat(renewal.subject()).isEqualTo("Shall we keep your details, Noor?");
        assertThat(renewal.textBody()).contains("Dear Noor,")
                .contains("<b>Meridian Search Partners FZ-LLC</b> would keep your details until")
                .contains("Yes, keep me:").contains("Let it end:").contains("https://meridian.example/privacy");
        assertThat(renewal.htmlBody()).contains("&lt;b&gt;Meridian Search Partners FZ-LLC&lt;/b&gt;")
                .doesNotContain("<b>Meridian");
    }

    private ResultActions call(MockHttpServletRequestBuilder request, String content) throws Exception {
        request.header("Authorization", "Bearer " + admin);
        if (content != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(content);
        }
        return mvc.perform(request);
    }
}
