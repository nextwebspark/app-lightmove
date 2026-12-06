package app.lightmove.api.candidate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.lightmove.api.IntegrationTest;
import app.lightmove.api.candidate.service.ConsentExpiryScanner;
import app.lightmove.api.core.email.model.EmailMessage;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;

/**
 * V280: the person answers on their own page — three equal answers about a position, two about future roles, and
 * renew or let it end — each its own link in the email, recorded only when the page posts it.
 */
@IntegrationTest
class ConsentChoicePageIntegrationTest extends PipelineFlowSupport {

    private static final Pattern PAGE_LINK = Pattern.compile("/privacy/([A-Za-z0-9_-]+)");
    private static final String TRACKING = """
            {"controllerName":"Meridian Search Partners FZ-LLC","privacyContactEmail":"privacy@meridian.example",
             "noticeUrl":"https://meridian.example/privacy","defaultLawfulBasis":"legitimate_interest",
             "trackConsent":true,"keepOnFile":true,"keepOnFileMonths":24}""";
    private static final String NOOR = "noor.haddad@example.com";

    @Autowired ConsentExpiryScanner scanner;

    private String cfo;
    private String person;

    @BeforeEach
    void aPersonOnAPosition() throws Exception {
        firm("Consent Page Firm");
        staff(put("/api/v1/workspace/candidate-privacy"), TRACKING).andExpect(status().isOk());
        cfo = mandate("Chief Financial Officer");
        person = add(cfo, """
                {"fullName":"Noor Haddad","linkedinUrl":"https://www.linkedin.com/in/noor-haddad/",
                 "emails":[{"value":"%s"}]}""".formatted(NOOR)).get("personId").asText();
    }

    @Test
    @DisplayName("a request about a position offers three answers as links, and opening the page records none of them")
    void aPositionRequestOffersThreeAnswers() throws Exception {
        String token = askAboutTheRole();
        EmailMessage request = emailTo(NOOR);
        assertThat(request.subject()).isEqualTo("May we consider you for a Chief Financial Officer role?");
        assertThat(request.textBody()).containsSubsequence(
                "Yes – this role and future roles:", "?answer=all_roles",
                "Yes – this role only:", "?answer=this_role",
                "No – please don't contact me:", "?answer=declined");

        mvc.perform(get("/api/v1/privacy/links/" + token).param("answer", "all_roles")).andExpect(status().isOk());
        mvc.perform(get("/api/v1/privacy/links/" + token).param("answer", "declined")).andExpect(status().isOk());
        JsonNode page = page(token);

        assertThat(page.get("ask").asText()).isEqualTo("position");
        assertThat(texts(page.get("choices"))).containsExactly("all_roles", "this_role", "declined");
        assertThat(page.get("choice").isNull()).as("nothing answered yet").isTrue();
        assertThat(statusOf("KEEP_ON_FILE")).isEqualTo("REQUESTED");
        assertThat(statusOf("MANDATE")).isEqualTo("REQUESTED");
        assertThat(answeredEvents()).as("a mail scanner opening every link records nothing").isZero();
        assertThat(db.queryForObject("select do_not_contact from app_lm_person where id = ?::uuid", Boolean.class,
                person)).isFalse();
    }

    @Test
    @DisplayName("yes to this role and future roles keeps them on file and on the position, proved by the page itself")
    void allRolesOnThePage() throws Exception {
        String token = askAboutTheRole();

        answer(token, "all_roles").andExpect(status().isNoContent());

        assertThat(db.queryForObject("select status || '|' || answered_via || '|' || answered_channel || '|'"
                        + " || wording_version || '|' || (valid_until > now() + interval '23 months')"
                        + " from app_lm_person_consent where person_id = ?::uuid and purpose = 'KEEP_ON_FILE'",
                String.class, person)).isEqualTo("GIVEN|PAGE|PRIVACY_PAGE|2026-12-06|true");
        assertThat(db.queryForObject("select status || '|' || (valid_until is null) from app_lm_person_consent"
                + " where person_id = ?::uuid and purpose = 'MANDATE' and project_id = ?::uuid", String.class,
                person, cfo)).as("while the position is open").isEqualTo("GIVEN|true");
        assertThat(db.queryForList("select via || '|' || wording_version || '|' || (wording is not null)"
                        + " from app_lm_person_consent_event where person_id = ?::uuid and action = 'ANSWERED'",
                String.class, person)).containsExactly("PAGE|2026-12-06|true", "PAGE|2026-12-06|true");
        assertThat(db.queryForObject("select count(*) from app_lm_person_note where person_id = ?::uuid", Long.class,
                person)).as("the page is the proof: no note").isZero();
        assertThat(db.queryForList("select details ->> 'choice' from app_lm_person_activity where person_id = ?::uuid"
                + " and kind = 'CONSENT_ANSWERED'", String.class, person)).containsExactly("all_roles");
        assertThat(db.queryForList("select metadata ->> 'choice' from app_lm_audit_event where workspace_id = ?::uuid"
                + " and event_type = 'PERSON_CONSENT_ANSWERED' and actor_user_id is null", String.class, workspaceId))
                .containsExactly("all_roles");
        Awaitility.await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(db.queryForList(
                "select kind from app_lm_notification where workspace_id = ?::uuid", String.class, workspaceId))
                .contains("CONSENT_ANSWERED"));
        assertThat(confirmation().textBody()).contains("Keep your details on file for future roles: Yes, until");
        assertThat(page(token).get("choice").asText()).as("a reopened link says what was chosen")
                .isEqualTo("all_roles");
    }

    @Test
    @DisplayName("yes to this role only answers the position and says no to future roles, so nothing waits or lapses")
    void thisRoleOnlyOnThePage() throws Exception {
        String token = askAboutTheRole();

        answer(token, "this_role").andExpect(status().isNoContent());

        assertThat(statusOf("MANDATE")).isEqualTo("GIVEN");
        assertThat(db.queryForObject("select status || '|' || (request_expires_at is null) from app_lm_person_consent"
                + " where person_id = ?::uuid and purpose = 'KEEP_ON_FILE'", String.class, person))
                .as("the future-roles question is answered, not left open").isEqualTo("DECLINED|true");
        assertThat(page(token).get("choice").asText()).isEqualTo("this_role");
        assertThat(db.queryForList("select details ->> 'choice' from app_lm_person_activity where person_id = ?::uuid"
                + " and kind = 'CONSENT_ANSWERED' and project_id = ?::uuid", String.class, person, cfo))
                .containsExactly("this_role");
        assertThat(db.queryForObject("select do_not_contact from app_lm_person where id = ?::uuid", Boolean.class,
                person)).as("a no to future roles is no objection").isFalse();

        scanner.scanAt(Instant.now().plus(Duration.ofDays(40)));
        assertThat(statusOf("KEEP_ON_FILE")).isEqualTo("DECLINED");
        assertThat(db.queryForObject("select count(*) from app_lm_person_activity where person_id = ?::uuid"
                + " and kind = 'CONSENT_EXPIRED'", Long.class, person)).as("never read as no answer").isZero();
    }

    @Test
    @DisplayName("no is their objection: every client loses them, nobody emails them, and a later yes is refused")
    void declinedOnThePage() throws Exception {
        String token = askAboutTheRole();

        answer(token, "declined").andExpect(status().isNoContent());

        assertThat(db.queryForObject("select do_not_contact_source from app_lm_person where id = ?::uuid",
                String.class, person)).isEqualTo("OBJECTED_ON_PRIVACY_PAGE");
        assertThat(statusOf("KEEP_ON_FILE")).isEqualTo("DECLINED");
        assertThat(statusOf("MANDATE")).isEqualTo("DECLINED");
        assertThat(db.queryForList("select client_hidden_reason from app_lm_project_candidate"
                + " where person_id = ?::uuid", String.class, person)).containsExactly("OBJECTED");
        assertThat(page(token).get("choice").asText()).isEqualTo("declined");
        assertThat(codeOf(answer(token, "all_roles").andExpect(status().isConflict()).andReturn()))
                .isEqualTo("PERSON_OBJECTION_HELD");
        Awaitility.await().during(Duration.ofSeconds(1)).atMost(Duration.ofSeconds(3)).until(() -> email.sent()
                .stream().noneMatch(message -> message.subject().startsWith("Your answer")));
    }

    @Test
    @DisplayName("only an answer the request offered is taken")
    void onlyOfferedAnswers() throws Exception {
        String token = askAboutTheRole();

        assertThat(body(answer(token, "none").andExpect(status().isBadRequest()).andReturn()).get("fieldErrors")
                .has("choice")).isTrue();
        assertThat(codeOf(answer(token, "maybe").andExpect(status().isBadRequest()).andReturn()))
                .isEqualTo("VALIDATION_FAILED");
        assertThat(codeOf(mvc.perform(post("/api/v1/privacy/links/" + token + "/consents")
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isBadRequest())
                .andReturn())).isEqualTo("VALIDATION_FAILED");
        assertThat(answeredEvents()).isZero();
    }

    @Test
    @DisplayName("a request about future roles offers yes or no, and a yes keeps them on file")
    void aBulkRequestOffersTwoAnswers() throws Exception {
        String omar = add(cfo, """
                {"fullName":"Omar Farouk","linkedinUrl":"https://www.linkedin.com/in/omar-farouk/",
                 "emails":[{"value":"omar.farouk@example.com"}]}""").get("personId").asText();
        assertThat(body(staff(post("/api/v1/candidates/bulk/consent-requests"), """
                {"personIds":["%s","%s"]}""".formatted(person, omar)).andExpect(status().isOk()).andReturn())
                .get("sent").asInt()).isEqualTo(2);

        EmailMessage request = emailTo(NOOR);
        assertThat(request.subject()).isEqualTo("Meridian Search Partners FZ-LLC would like your permission");
        assertThat(request.textBody()).containsSubsequence("Yes – keep me for future roles:", "?answer=all_roles",
                "No – please don't contact me:", "?answer=declined").doesNotContain("?answer=this_role");
        String noorToken = tokenOf(request);
        String omarToken = tokenOf(emailTo("omar.farouk@example.com"));
        JsonNode page = page(noorToken);
        assertThat(page.get("ask").asText()).isEqualTo("future_roles");
        assertThat(texts(page.get("choices"))).containsExactly("all_roles", "declined");
        assertThat(body(answer(noorToken, "this_role").andExpect(status().isBadRequest()).andReturn())
                .get("fieldErrors").has("choice")).isTrue();

        answer(noorToken, "all_roles").andExpect(status().isNoContent());
        answer(omarToken, "declined").andExpect(status().isNoContent());

        assertThat(statusOf("KEEP_ON_FILE")).isEqualTo("GIVEN");
        assertThat(db.queryForObject("select c.status || '|' || p.do_not_contact_source from app_lm_person_consent c"
                + " join app_lm_person p on p.id = c.person_id where c.person_id = ?::uuid", String.class, omar))
                .isEqualTo("DECLINED|OBJECTED_ON_PRIVACY_PAGE");
    }

    @Test
    @DisplayName("Yes, keep me renews from the day the consent ends")
    void renewalYes() throws Exception {
        Instant endsAt = keptOnFileEndingSoon();
        scanner.scanAt(Instant.now());
        EmailMessage renewal = emailTo(NOOR);
        assertThat(renewal.textBody()).containsSubsequence("Yes, keep me:", "?answer=all_roles",
                "Let it end:", "?answer=none");
        String token = tokenOf(renewal);
        JsonNode page = page(token);
        assertThat(page.get("ask").asText()).isEqualTo("renewal");
        assertThat(texts(page.get("choices"))).containsExactly("all_roles", "none");

        answer(token, "all_roles").andExpect(status().isNoContent());

        assertThat(db.queryForObject("select status = 'GIVEN' and valid_until = ? from app_lm_person_consent"
                        + " where person_id = ?::uuid and purpose = 'KEEP_ON_FILE'", Boolean.class,
                Timestamp.from(endsAt.atZone(ZoneOffset.UTC).plusMonths(24).toInstant()), person)).isTrue();
        assertThat(answeredEvents()).isEqualTo(1);
    }

    @Test
    @DisplayName("Let it end records nothing: the consent runs to its own date, and only the request closes")
    void renewalLetItEnd() throws Exception {
        Instant endsAt = keptOnFileEndingSoon();
        scanner.scanAt(Instant.now());
        String token = tokenOf(emailTo(NOOR));

        answer(token, "none").andExpect(status().isNoContent());

        assertThat(db.queryForObject("select status = 'GIVEN' and valid_until = ? and request_expires_at is null"
                        + " from app_lm_person_consent where person_id = ?::uuid and purpose = 'KEEP_ON_FILE'",
                Boolean.class, Timestamp.from(endsAt), person)).isTrue();
        assertThat(answeredEvents()).isZero();
        assertThat(db.queryForList("select metadata ->> 'choice' || '|' || (metadata ->> 'ask')"
                + " from app_lm_audit_event where workspace_id = ?::uuid and event_type = 'PERSON_CONSENT_ANSWERED'",
                String.class, workspaceId)).containsExactly("none|renewal");
        assertThat(db.queryForObject("select count(*) from app_lm_person_activity where person_id = ?::uuid"
                + " and kind = 'CONSENT_ANSWERED' and details ->> 'via' = 'page'", Long.class, person)).isZero();
    }

    @Test
    @DisplayName("a yes cleared as a mistake is never expired, closed or asked to renew")
    void aClearedAnswerIsLeftAlone() throws Exception {
        choose("""
                {"choice":"all_roles","note":{"kind":"call","body":"Happy to be kept on file."}}""");
        choose("""
                {"choice":"none","note":{"kind":"general","body":"Recorded on the wrong person."}}""");
        db.update("update app_lm_person_consent set valid_until = now() + interval '10 days',"
                + " request_expires_at = now() - interval '1 day' where person_id = ?::uuid", person);
        email.clear();

        scanner.scanAt(Instant.now());

        assertThat(statusOf("KEEP_ON_FILE")).isEqualTo("CLEARED");
        assertThat(db.queryForObject("select count(*) from app_lm_person_consent_event where person_id = ?::uuid"
                + " and action in ('EXPIRED', 'REQUESTED')", Long.class, person)).isZero();
        scanner.scanAt(Instant.now().plus(Duration.ofDays(40)));
        assertThat(statusOf("KEEP_ON_FILE")).isEqualTo("CLEARED");
        assertThat(email.sent()).noneMatch(message -> message.subject().startsWith("Your consent"));
    }

    private String askAboutTheRole() throws Exception {
        staff(post("/api/v1/candidates/" + person + "/consent-requests"), """
                {"projectId":"%s"}""".formatted(cfo)).andExpect(status().isOk());
        return tokenOf(emailTo(NOOR));
    }

    /** Kept on file two years ago, ending in ten days: what the daily scan asks to renew. */
    private Instant keptOnFileEndingSoon() throws Exception {
        choose("""
                {"choice":"all_roles","note":{"kind":"call","body":"Happy to be kept on file."}}""");
        db.update("update app_lm_person_consent set valid_until = date_trunc('day', now()) + interval '10 days',"
                + " answered_at = now() - interval '2 years' where person_id = ?::uuid and purpose = 'KEEP_ON_FILE'",
                person);
        email.clear();
        return db.queryForObject("select valid_until from app_lm_person_consent where person_id = ?::uuid"
                + " and purpose = 'KEEP_ON_FILE'", Timestamp.class, person).toInstant();
    }

    private void choose(String json) throws Exception {
        staff(put("/api/v1/candidates/" + person + "/consent"), json).andExpect(status().isOk());
    }

    private ResultActions answer(String token, String choice) throws Exception {
        return mvc.perform(post("/api/v1/privacy/links/" + token + "/consents")
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"choice":"%s"}""".formatted(choice)));
    }

    private JsonNode page(String token) throws Exception {
        return body(mvc.perform(get("/api/v1/privacy/links/" + token)).andExpect(status().isOk()).andReturn());
    }

    private String statusOf(String purpose) {
        return db.queryForObject("select status from app_lm_person_consent where person_id = ?::uuid"
                + " and purpose = ?", String.class, person, purpose);
    }

    private long answeredEvents() {
        return db.queryForObject("select count(*) from app_lm_person_consent_event where person_id = ?::uuid"
                + " and action = 'ANSWERED'", Long.class, person);
    }

    private EmailMessage confirmation() {
        return Awaitility.await().atMost(Duration.ofSeconds(10))
                .until(() -> email.sent().stream().filter(message -> NOOR.equalsIgnoreCase(message.to()))
                        .filter(message -> message.subject().startsWith("Your answer")).findFirst(),
                        Optional::isPresent)
                .orElseThrow();
    }

    private EmailMessage emailTo(String address) {
        return Awaitility.await().atMost(Duration.ofSeconds(10))
                .until(() -> email.sent().reversed().stream()
                        .filter(message -> address.equalsIgnoreCase(message.to())).findFirst(), Optional::isPresent)
                .orElseThrow();
    }

    private static String tokenOf(EmailMessage message) {
        Matcher matcher = PAGE_LINK.matcher(message.textBody());
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }

    private static List<String> texts(JsonNode array) {
        List<String> values = new ArrayList<>();
        array.forEach(value -> values.add(value.asText()));
        return values;
    }

    private ResultActions staff(MockHttpServletRequestBuilder request, String json) throws Exception {
        return mvc.perform(request.header("Authorization", "Bearer " + admin)
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }
}
