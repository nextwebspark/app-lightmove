package app.lightmove.api.candidate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.lightmove.api.FixtureJdbc;
import app.lightmove.api.FlowTestSupport;
import app.lightmove.api.IntegrationTest;
import app.lightmove.api.core.tenant.WorkspaceScope;
import app.lightmove.api.retention.service.CandidateRetentionService;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;

/** #1475: each consent standing's clock, the position's close starting the light-green one, and the review that reads them. */
@IntegrationTest
class ConsentTimersIntegrationTest extends FlowTestSupport {

    private static final String CONSENT_MODE = """
            {"controllerName":"Meridian Search Partners FZ-LLC","privacyContactEmail":"privacy@meridian.example",
             "noticeUrl":"https://meridian.example/privacy","defaultLawfulBasis":"legitimate_interest",
             "privacyMode":"consent","keepOnFile":true,"keepOnFileMonths":24}""";

    @Autowired @FixtureJdbc JdbcTemplate db;
    @Autowired CandidateRetentionService retention;

    private String admin;
    private String workspace;
    private String position;

    @BeforeEach
    void setUp() throws Exception {
        String address = "leila@" + domain;
        workspace = createWorkspace(verifiedUser("Leila Haddad", address), "Timing Firm");
        admin = login(address);
        call(put("/api/v1/workspace/candidate-privacy"), CONSENT_MODE).andExpect(status().isOk());
        position = mandate("Chief Financial Officer");
    }

    @Test
    @DisplayName("closing the position starts a twelve-month clock on its consents; reopening it stops the clock")
    void positionCloseStartsTheClock() throws Exception {
        String person = filed("Noor Haddad", "noor-haddad");
        recordForPosition(person);
        assertThat(validUntil(person)).isNull();
        assertThat(standingOf(person).get("tone").asText()).isEqualTo("for_a_position");
        assertThat(standingOf(person).get("heldWhileOpen").asBoolean()).isTrue();

        call(post("/api/v1/projects/" + position + "/archive"), """
                {"confirmName":"Chief Financial Officer"}""").andExpect(status().isOk());
        Instant archivedAt = db.queryForObject("select archived_at from app_lm_project where id = ?::uuid",
                Timestamp.class, UUID.fromString(position)).toInstant();
        assertThat(validUntil(person)).isEqualTo(archivedAt.atZone(ZoneOffset.UTC).plusMonths(12).toInstant());
        assertThat(standingOf(person).get("reviewFrom").asText()).startsWith(
                archivedAt.atZone(ZoneOffset.UTC).plusMonths(12).toLocalDate().toString());

        call(post("/api/v1/projects/" + position + "/restore"), null).andExpect(status().isOk());
        assertThat(validUntil(person)).as("open again, held with no date").isNull();

        // A date already past, not yet expired by the daily scan, stays: restoring never revives an ended consent.
        call(post("/api/v1/projects/" + position + "/archive"), """
                {"confirmName":"Chief Financial Officer"}""").andExpect(status().isOk());
        db.update("update app_lm_person_consent set valid_until = now() - interval '1 day' where person_id = ?::uuid",
                UUID.fromString(person));
        call(post("/api/v1/projects/" + position + "/restore"), null).andExpect(status().isOk());
        assertThat(validUntil(person)).isNotNull();
    }

    @Test
    @DisplayName("a workspace that only sends notices keeps its single period: a consent clock holds nobody there")
    void noticesModeKeepsItsPeriod() throws Exception {
        String person = filed("Notice Person", "notice-person");
        recordForPosition(person);
        call(post("/api/v1/projects/" + position + "/archive"), """
                {"confirmName":"Chief Financial Officer"}""").andExpect(status().isOk());
        call(put("/api/v1/workspace/candidate-privacy"), CONSENT_MODE.replace("\"consent\",\"keepOnFile\"",
                "\"notices\",\"keepOnFile\"")).andExpect(status().isOk());
        age(person, "30 months");

        assertThat(WorkspaceScope.call(UUID.fromString(workspace),
                () -> retention.period(UUID.fromString(workspace)).consentClocks())).isFalse();
        assertThat(due()).as("the 24-month period alone decides; the position consent is not a clock here")
                .containsExactly(person);
        assertThat(body(call(get("/api/v1/candidates/" + person), null).andReturn()).at("/privacy/standing").isNull())
                .as("nothing draws the standing outside consent mode").isTrue();
    }

    @Test
    @DisplayName("in consent mode the review lists no consent after six months, and not whoever a clock still holds")
    void reviewReadsTheClocks() throws Exception {
        String grey = filed("Grey Person", "grey-person");
        String forPosition = filed("Light Green", "light-green");
        String asked = filed("Orange Person", "orange-person");
        String declined = filed("Declined Person", "declined-person");
        recordForPosition(forPosition);
        record(declined, "keep_on_file", "declined");
        call(post("/api/v1/projects/" + position + "/archive"), """
                {"confirmName":"Chief Financial Officer"}""").andExpect(status().isOk());
        for (String person : List.of(grey, forPosition, asked, declined)) {
            age(person, "8 months");
        }
        db.update("""
                insert into app_lm_person_consent (workspace_id, person_id, purpose, status, requested_at,
                                                   request_expires_at)
                values (?::uuid, ?::uuid, 'KEEP_ON_FILE', 'EXPIRED', now() - interval '40 days', null)""",
                UUID.fromString(workspace), UUID.fromString(asked));

        assertThat(WorkspaceScope.call(UUID.fromString(workspace),
                () -> retention.period(UUID.fromString(workspace)).consentClocks())).isTrue();
        assertThat(due()).as("grey, and a decline, after six months; a position consent and an ask still hold")
                .containsExactlyInAnyOrder(grey, declined);
        assertThat(standingOf(asked).get("tone").asText()).isEqualTo("asked");
        assertThat(standingOf(declined).get("tone").asText()).isEqualTo("no_consent");
    }

    private List<String> due() {
        return WorkspaceScope.call(UUID.fromString(workspace),
                () -> retention.due(UUID.fromString(workspace), 50, 0).people().stream()
                        .map(person -> person.personId().toString()).toList());
    }

    private void age(String person, String interval) {
        db.update("update app_lm_person set created_at = now() - interval '" + interval + "' where id = ?::uuid",
                UUID.fromString(person));
        db.update("update app_lm_person_activity set occurred_at = now() - interval '" + interval + "'"
                + " where person_id = ?::uuid and kind not like 'CONSENT_%'", UUID.fromString(person));
    }

    private void recordForPosition(String person) throws Exception {
        call(post("/api/v1/candidates/" + person + "/consents/recorded"), """
                {"purpose":"mandate","projectIds":["%s"],"answer":"given","answeredOn":"%s","channel":"phone"}"""
                .formatted(position, today())).andExpect(status().isOk());
    }

    private void record(String person, String purpose, String answer) throws Exception {
        call(post("/api/v1/candidates/" + person + "/consents/recorded"), """
                {"purpose":"%s","answer":"%s","answeredOn":"%s","channel":"email"}"""
                .formatted(purpose, answer, today())).andExpect(status().isOk());
    }

    private Instant validUntil(String person) {
        Timestamp until = db.queryForObject("select valid_until from app_lm_person_consent where person_id = ?::uuid"
                + " and purpose = 'MANDATE'", Timestamp.class, UUID.fromString(person));
        return until == null ? null : until.toInstant();
    }

    private JsonNode standingOf(String person) throws Exception {
        return body(call(get("/api/v1/candidates/" + person), null).andExpect(status().isOk()).andReturn())
                .at("/privacy/standing");
    }

    private String filed(String fullName, String slug) throws Exception {
        return body(call(post("/api/v1/projects/" + position + "/candidates"), """
                {"fullName":"%s","linkedinUrl":"https://www.linkedin.com/in/%s/"}""".formatted(fullName, slug))
                .andExpect(status().isCreated()).andReturn()).get("personId").asText();
    }

    private String mandate(String positionTitle) throws Exception {
        String clientId = body(call(post("/api/v1/clients"), """
                {"customName":"%s Unit"}""".formatted(positionTitle)).andReturn()).get("id").asText();
        return body(call(post("/api/v1/projects"), """
                {"clientId":"%s","positionTitle":"%s"}""".formatted(clientId, positionTitle))
                .andExpect(status().isCreated()).andReturn()).get("id").asText();
    }

    private ResultActions call(MockHttpServletRequestBuilder request, String content) throws Exception {
        request.header("Authorization", "Bearer " + admin);
        if (content != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(content);
        }
        return mvc.perform(request);
    }

    private static String today() {
        return java.time.LocalDate.now(ZoneOffset.UTC).toString();
    }
}
