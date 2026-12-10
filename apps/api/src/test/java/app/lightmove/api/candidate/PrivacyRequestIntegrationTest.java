package app.lightmove.api.candidate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.lightmove.api.FixtureJdbc;
import app.lightmove.api.FlowTestSupport;
import app.lightmove.api.IntegrationTest;
import app.lightmove.api.candidate.service.PrivacyRequestDueScanner;
import app.lightmove.api.core.email.model.EmailMessage;
import app.lightmove.api.notification.service.NotificationEmails;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;

/** Privacy requests (privacy plan phase 5): every request a firm must answer, with its due date and its answer. */
@IntegrationTest
class PrivacyRequestIntegrationTest extends FlowTestSupport {

    private static final Pattern PAGE_LINK = Pattern.compile("/privacy/([A-Za-z0-9_-]+)");
    private static final String SETTINGS = """
            {"controllerName":"Meridian Search Partners FZ-LLC","privacyContactEmail":"privacy@meridian.example",
             "noticeUrl":"https://meridian.example/privacy","defaultLawfulBasis":"legitimate_interest"}""";
    private static final String REQUESTS = "/api/v1/workspace/privacy-requests";

    @Autowired @FixtureJdbc JdbcTemplate db;
    @Autowired PrivacyRequestDueScanner dueScanner;
    @Autowired NotificationEmails notificationEmails;

    private String admin;
    private String workspace;
    private String position;
    private String person;

    @BeforeEach
    void setUp() throws Exception {
        String address = "yasmin@" + domain;
        workspace = createWorkspace(verifiedUser("Yasmin Haddad", address), "Requesting Firm");
        admin = login(address);
        position = mandate("Chief Financial Officer");
        person = filed("Noor Haddad", "noor-haddad", "noor@example.com");
        call(put("/api/v1/workspace/candidate-privacy"), SETTINGS).andExpect(status().isOk());
    }

    @Test
    @DisplayName("a request from the privacy page is listed once, due a calendar month after it arrived")
    void pageRequestsAreListed() throws Exception {
        String token = tokenOfNoticeTo(person, "noor@example.com");
        askOnPage(token, "copy");
        db.update("update app_lm_person_activity set occurred_at = occurred_at - interval '2 days'"
                + " where person_id = ?::uuid and kind = 'PRIVACY_REQUEST_RECEIVED'", person);
        askOnPage(token, "copy");
        askOnPage(token, "deletion");

        JsonNode open = body(call(get(REQUESTS), null).andExpect(status().isOk()).andReturn());
        assertThat(open.get("requests")).hasSize(2);
        JsonNode copy = open.get("requests").get(0);
        assertThat(copy.get("personName").asText()).isEqualTo("Noor Haddad");
        assertThat(copy.get("source").asText()).isEqualTo("privacy_page");
        LocalDate received = LocalDate.parse(copy.get("receivedOn").asText());
        assertThat(LocalDate.parse(copy.get("dueOn").asText())).isEqualTo(received.plusMonths(1));
        assertThat(List.of(open.get("requests").get(0).get("right").asText(),
                open.get("requests").get(1).get("right").asText())).containsExactlyInAnyOrder("copy", "deletion");
    }

    @Test
    @DisplayName("an admin logs a request that came another way, once, with their own reference and never the name")
    void loggedRequests() throws Exception {
        String today = LocalDate.now(ZoneOffset.UTC).minusDays(1).toString();
        JsonNode logged = body(call(post(REQUESTS), """
                {"personId":"%s","right":"correction","receivedOn":"%s","reference":"DSR-14"}"""
                .formatted(person, today)).andExpect(status().isCreated()).andReturn());
        assertThat(logged.get("right").asText()).isEqualTo("correction");
        assertThat(logged.get("source").asText()).isEqualTo("logged");
        assertThat(logged.get("loggedByName").asText()).isEqualTo("Yasmin Haddad");
        assertThat(logged.get("reference").asText()).isEqualTo("DSR-14");

        call(post(REQUESTS), """
                {"personId":"%s","right":"correction","receivedOn":"%s"}""".formatted(person, today))
                .andExpect(status().isBadRequest());
        call(post(REQUESTS), """
                {"personId":"%s","right":"other","receivedOn":"%s","reference":"haddad-1"}"""
                .formatted(person, today)).andExpect(status().isBadRequest());
        JsonNode objection = body(call(post(REQUESTS), """
                {"personId":"%s","right":"objection","receivedOn":"%s"}""".formatted(person, today))
                .andExpect(status().isBadRequest()).andReturn());
        assertThat(objection.get("fieldErrors").get("right").asString()).isEqualTo("Choose what they asked for");
        call(post(REQUESTS), """
                {"personId":"%s","right":"other","receivedOn":"%s","reference":"%s"}"""
                .formatted(person, today, "D".repeat(41))).andExpect(status().isBadRequest());

        assertThat(db.queryForList("select metadata ->> 'requestReference' from app_lm_audit_event"
                + " where event_type = 'PERSON_PRIVACY_REQUEST_LOGGED' and workspace_id = ?::uuid", String.class,
                workspace)).containsExactly("DSR-14");
    }

    @Test
    @DisplayName("marking a request answered takes it off the list and audits it; it cannot be answered twice")
    void markAnswered() throws Exception {
        String id = log("other", LocalDate.now(ZoneOffset.UTC)).get("id").asText();

        call(post(REQUESTS + "/" + id + "/answered"), null).andExpect(status().isNoContent());
        call(post(REQUESTS + "/" + id + "/answered"), null).andExpect(status().isNotFound());

        assertThat(body(call(get(REQUESTS), null).andReturn()).get("requests")).isEmpty();
        assertThat(db.queryForObject("select answered_how from app_lm_privacy_request where id = ?::uuid",
                String.class, id)).isEqualTo("MARKED");
        assertThat(db.queryForList("select event_type from app_lm_audit_event where workspace_id = ?::uuid"
                + " and event_type in ('PERSON_PRIVACY_REQUEST_LOGGED', 'PERSON_PRIVACY_REQUEST_ANSWERED')",
                String.class, workspace))
                .containsExactlyInAnyOrder("PERSON_PRIVACY_REQUEST_LOGGED", "PERSON_PRIVACY_REQUEST_ANSWERED");
    }

    @Test
    @DisplayName("an export answers the copy and an erasure everything left, which outlives the person unlinked")
    void exportAndErasureAnswer() throws Exception {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        String copy = log("copy", today).get("id").asText();
        String correction = log("correction", today).get("id").asText();

        call(get("/api/v1/candidates/" + person + "/subject-access-export"), null).andExpect(status().isOk());
        assertThat(db.queryForObject("select answered_how from app_lm_privacy_request where id = ?::uuid",
                String.class, copy)).isEqualTo("EXPORTED");
        assertThat(db.queryForObject("select answered_at from app_lm_privacy_request where id = ?::uuid",
                Instant.class, correction)).isNull();

        call(post("/api/v1/candidates/" + person + "/erase"), """
                {"confirmName":"Noor Haddad"}""").andExpect(status().isOk());
        assertThat(db.queryForList("select coalesce(answered_how, 'OPEN') || ':' || (person_id is null)"
                + " from app_lm_privacy_request where workspace_id = ?::uuid", String.class, workspace))
                .containsExactlyInAnyOrder("EXPORTED:true", "ERASED:true");
        assertThat(body(call(get(REQUESTS), null).andReturn()).get("requests")).isEmpty();
    }

    @Test
    @DisplayName("a week before a request is due every admin is reminded once, in the bell and by email; never late")
    void reminders() throws Exception {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        log("copy", today.minusDays(25));
        log("correction", today);
        log("deletion", today.minusDays(40));

        assertThat(dueScanner.scanAt(Instant.now())).isEqualTo(1);
        assertThat(dueScanner.scanAt(Instant.now())).isZero();

        Awaitility.await().atMost(Duration.ofSeconds(10)).until(() -> db.queryForList(
                "select kind from app_lm_notification where workspace_id = ?::uuid", String.class, workspace)
                .contains("PRIVACY_REQUEST_DUE"));
        notificationEmails.emailUnreadAt(Instant.now().plus(1, ChronoUnit.HOURS));
        assertThat(email.subjectsFor("yasmin@" + domain)).contains("A privacy request is due soon");
    }

    private JsonNode log(String right, LocalDate receivedOn) throws Exception {
        return body(call(post(REQUESTS), """
                {"personId":"%s","right":"%s","receivedOn":"%s"}""".formatted(person, right, receivedOn))
                .andExpect(status().isCreated()).andReturn());
    }

    private void askOnPage(String token, String kind) throws Exception {
        mvc.perform(post("/api/v1/privacy/links/" + token + "/requests")
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"kind":"%s"}""".formatted(kind)))
                .andExpect(status().isNoContent());
    }

    private String tokenOfNoticeTo(String personId, String address) throws Exception {
        call(post("/api/v1/candidates/" + personId + "/privacy-notice"), null).andExpect(status().isOk());
        EmailMessage notice = Awaitility.await().atMost(Duration.ofSeconds(10))
                .until(() -> email.sent().reversed().stream()
                        .filter(message -> address.equalsIgnoreCase(message.to())).findFirst(), Optional::isPresent)
                .orElseThrow();
        Matcher matcher = PAGE_LINK.matcher(notice.textBody());
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }

    private String filed(String fullName, String slug, String address) throws Exception {
        return body(call(post("/api/v1/projects/" + position + "/candidates"), """
                {"fullName":"%s","linkedinUrl":"https://www.linkedin.com/in/%s/","emails":[{"value":"%s"}]}"""
                .formatted(fullName, slug, address)).andExpect(status().isCreated()).andReturn())
                .get("personId").asText();
    }

    private ResultActions call(MockHttpServletRequestBuilder request, String content) throws Exception {
        request.header("Authorization", "Bearer " + admin);
        if (content != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(content);
        }
        return mvc.perform(request);
    }

    private String mandate(String positionTitle) throws Exception {
        String clientId = body(call(post("/api/v1/clients"), """
                {"customName":"%s Unit"}""".formatted(positionTitle)).andReturn()).get("id").asText();
        return body(call(post("/api/v1/projects"), """
                {"clientId":"%s","positionTitle":"%s"}""".formatted(clientId, positionTitle))
                .andExpect(status().isCreated()).andReturn()).get("id").asText();
    }
}
