package app.lightmove.api.candidate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.lightmove.api.FixtureJdbc;
import app.lightmove.api.FlowTestSupport;
import app.lightmove.api.IntegrationTest;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;

/** #1474: a recorded answer says who, how, when, for which position and under which notice version. */
@IntegrationTest
class ConsentRecordIntegrationTest extends FlowTestSupport {

    private static final String FIRM = """
            {"controllerName":"Meridian Search Partners FZ-LLC","privacyContactEmail":"privacy@meridian.example",
             "noticeUrl":"https://meridian.example/privacy","defaultLawfulBasis":"consent","privacyMode":"consent",
             "keepOnFile":true,"keepOnFileMonths":24}""";

    @Autowired @FixtureJdbc JdbcTemplate db;

    private String admin;
    private String cfo;
    private String treasurer;
    private String person;
    private String other;

    @BeforeEach
    void setUp() throws Exception {
        String address = "leila@" + domain;
        createWorkspace(verifiedUser("Leila Haddad", address), "Recording Firm");
        admin = login(address);
        call(put("/api/v1/workspace/candidate-privacy"), FIRM).andExpect(status().isOk());
        cfo = mandate("Chief Financial Officer");
        treasurer = mandate("Group Treasurer");
        person = filed(cfo, "Noor Haddad", "noor-haddad");
        filed(treasurer, "Noor Haddad", "noor-haddad");
        other = filed(cfo, "Omar Farouk", "omar-farouk");
    }

    @Test
    @DisplayName("a consent for two positions is two rows, each with the minute, how it came, their words and the notice")
    void consentForPositions() throws Exception {
        publish("2026-09").andExpect(status().isCreated());
        Instant at = Instant.now().minus(2, ChronoUnit.HOURS);

        JsonNode record = body(record("""
                {"purpose":"mandate","projectIds":["%s","%s"],"answer":"given","answeredAt":"%s","channel":"phone",
                 "evidence":{"text":"Happy to be put forward for both."}}""".formatted(cfo, treasurer, at))
                .andExpect(status().isOk()).andReturn());

        List<Map<String, Object>> rows = db.queryForList("""
                select project_id::text, status, answered_channel, evidence_text, notice_version, answered_at, valid_until
                from app_lm_person_consent where person_id = ?::uuid and purpose = 'MANDATE'""", UUID.fromString(person));
        assertThat(rows).hasSize(2).allSatisfy(row -> {
            assertThat(row.get("status")).isEqualTo("GIVEN");
            assertThat(row.get("answered_channel")).isEqualTo("PHONE");
            assertThat(row.get("evidence_text")).isEqualTo("Happy to be put forward for both.");
            assertThat(row.get("notice_version")).isEqualTo("2026-09");
            assertThat(((java.sql.Timestamp) row.get("answered_at")).toInstant())
                    .isEqualTo(at.truncatedTo(ChronoUnit.MINUTES));
            assertThat(row.get("valid_until")).as("live while the position is open").isNull();
        });
        assertThat(rows).extracting(row -> row.get("project_id")).containsExactlyInAnyOrder(cfo, treasurer);
        assertThat(db.queryForList("""
                select channel from app_lm_person_consent_event
                where person_id = ?::uuid and action = 'RECORDED'""", String.class, UUID.fromString(person)))
                .containsExactly("PHONE", "PHONE");

        JsonNode consent = record.at("/privacy/consents/0");
        assertThat(consent.get("purpose").asText()).isEqualTo("mandate");
        assertThat(consent.get("channel").asText()).isEqualTo("phone");
        assertThat(consent.get("evidenceText").asText()).isEqualTo("Happy to be put forward for both.");
        assertThat(consent.get("noticeVersion").asText()).isEqualTo("2026-09");
        assertThat(record.at("/privacy/consentWarning").asBoolean())
                .as("a consent for a position they are on holds them").isFalse();
    }

    @Test
    @DisplayName("a consent for a position already closed runs to twelve months after it closed")
    void closedPosition() throws Exception {
        Instant closedAt = Instant.now().minus(30, ChronoUnit.DAYS).truncatedTo(ChronoUnit.MICROS);
        db.update("update app_lm_project set archived_at = ?, archived_by = created_by where id = ?::uuid",
                java.sql.Timestamp.from(closedAt), UUID.fromString(treasurer));

        record("""
                {"purpose":"mandate","projectIds":["%s"],"answer":"given","answeredOn":"%s","channel":"meeting"}"""
                .formatted(treasurer, java.time.LocalDate.now(java.time.ZoneOffset.UTC))).andExpect(status().isOk());

        Instant until = db.queryForObject("select valid_until from app_lm_person_consent where person_id = ?::uuid"
                + " and project_id = ?::uuid", java.sql.Timestamp.class, UUID.fromString(person),
                UUID.fromString(treasurer)).toInstant();
        assertThat(until).isEqualTo(closedAt.atZone(java.time.ZoneOffset.UTC).plusMonths(12).toInstant());
    }

    @Test
    @DisplayName("a declined answer keeps its proof, and the evidence can be one of their own documents only")
    void evidence() throws Exception {
        String theirs = upload(person, "Consent note.pdf");
        String notTheirs = upload(other, "Someone else.pdf");

        assertThat(body(record("""
                {"purpose":"keep_on_file","answer":"declined","answeredOn":"%s","channel":"email",
                 "evidence":{"documentId":"%s"}}""".formatted(today(), notTheirs))
                .andExpect(status().isBadRequest()).andReturn()).get("fieldErrors").has("evidence")).isTrue();
        assertThat(body(record("""
                {"purpose":"keep_on_file","answer":"declined","answeredOn":"%s","channel":"privacy_page"}"""
                .formatted(today())).andExpect(status().isBadRequest()).andReturn()).get("fieldErrors").has("channel"))
                .isTrue();
        assertThat(body(record("""
                {"purpose":"mandate","answer":"given","answeredOn":"%s"}""".formatted(today()))
                .andExpect(status().isBadRequest()).andReturn()).get("fieldErrors").has("projectIds")).isTrue();
        assertThat(body(record("""
                {"purpose":"keep_on_file","answer":"given","answeredAt":"%s"}"""
                .formatted(Instant.now().plus(2, ChronoUnit.HOURS))).andExpect(status().isBadRequest()).andReturn())
                .get("fieldErrors").has("answeredAt")).isTrue();

        JsonNode record = body(record("""
                {"purpose":"keep_on_file","answer":"declined","answeredOn":"%s","channel":"email",
                 "evidence":{"documentId":"%s"}}""".formatted(today(), theirs)).andExpect(status().isOk()).andReturn());
        assertThat(record.at("/privacy/consents/0/status").asText()).isEqualTo("declined");
        assertThat(record.at("/privacy/consents/0/evidenceDocumentId").asText()).isEqualTo(theirs);
        assertThat(record.at("/privacy/consentWarning").asBoolean()).as("a decline holds nobody").isTrue();
        assertThat(body(call(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete(
                "/api/v1/candidates/" + person + "/documents/" + theirs), null)
                .andExpect(status().isConflict()).andReturn()).get("code").asText())
                .as("a consent's proof stays while the consent does").isEqualTo("CONSENT_EVIDENCE_IN_USE");

        String register = call(get("/api/v1/candidates/export/consent-register"), null).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(register).contains("Recorded by,How,Evidence,Notice version").contains("Email")
                .contains(",1 file,")
                .doesNotContain("Consent note.pdf");
    }

    @Test
    @DisplayName("a notice version is published once, every telling records the one in force, and older ones are counted")
    void noticeVersions() throws Exception {
        call(post("/api/v1/candidates/" + other + "/privacy-notice/marked"), """
                {"notifiedOn":"%s"}""".formatted(today())).andExpect(status().isOk());
        publish("2026-09").andExpect(status().isCreated());
        assertThat(body(call(get("/api/v1/workspace/candidate-privacy/notice-versions"), null).andReturn())
                .get("toldUnderOlder").asLong()).as("told before the first version: under none, so older").isEqualTo(1);
        assertThat(codeOf(publish("2026-09").andExpect(status().isConflict()).andReturn()))
                .isEqualTo("PRIVACY_NOTICE_VERSION_TAKEN");
        assertThat(body(call(post("/api/v1/workspace/candidate-privacy/notice-versions"), """
                {"version":"2026-10","noticeUrl":"http://meridian.example/privacy"}""")
                .andExpect(status().isBadRequest()).andReturn()).get("fieldErrors").has("noticeUrl")).isTrue();

        call(post("/api/v1/candidates/" + person + "/privacy-notice/marked"), """
                {"notifiedOn":"%s"}""".formatted(today())).andExpect(status().isOk());
        assertThat(db.queryForObject("select privacy_notice_version from app_lm_person where id = ?::uuid",
                String.class, UUID.fromString(person))).isEqualTo("2026-09");

        JsonNode versions = body(publish("2026-12").andExpect(status().isCreated()).andReturn());
        assertThat(versions.at("/versions/0/version").asText()).isEqualTo("2026-12");
        assertThat(versions.at("/versions/0/current").asBoolean()).isTrue();
        assertThat(versions.at("/versions/1/current").asBoolean()).isFalse();
        assertThat(versions.get("toldUnderOlder").asLong()).isEqualTo(2);
        assertThat(body(call(get("/api/v1/candidates?view=notice_outdated"), null).andExpect(status().isOk())
                .andReturn()).at("/viewCounts/noticeOutdated").asLong()).isEqualTo(2);

        JsonNode settings = body(call(get("/api/v1/workspace/candidate-privacy"), null).andReturn());
        assertThat(settings.get("noticeVersion").asText()).isEqualTo("2026-12");
        assertThat(settings.get("noticeUrl").asText()).isEqualTo("https://meridian.example/privacy-2026-12");

        // Once versioned, a link changes only with a new version: never one text under two names.
        JsonNode refused = body(call(put("/api/v1/workspace/candidate-privacy"), FIRM.replace(
                "https://meridian.example/privacy\"", "https://meridian.example/elsewhere\""))
                .andExpect(status().isConflict()).andReturn());
        assertThat(refused.get("code").asText()).isEqualTo("PRIVACY_NOTICE_LINK_VERSIONED");
        call(put("/api/v1/workspace/candidate-privacy"), FIRM.replace(
                "https://meridian.example/privacy\"", "https://meridian.example/privacy-2026-12\""))
                .andExpect(status().isOk());
    }

    private ResultActions publish(String version) throws Exception {
        return call(post("/api/v1/workspace/candidate-privacy/notice-versions"), """
                {"version":"%s","noticeUrl":"https://meridian.example/privacy-%s"}""".formatted(version, version));
    }

    private ResultActions record(String json) throws Exception {
        return call(post("/api/v1/candidates/" + person + "/consents/recorded"), json);
    }

    private String upload(String personId, String fileName) throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", fileName, "application/pdf",
                ("%PDF-1.7\n" + fileName).getBytes(StandardCharsets.US_ASCII));
        return body(mvc.perform(multipart("/api/v1/candidates/" + personId + "/documents").file(file)
                        .param("category", "consent_evidence")
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isCreated()).andReturn()).at("/document/id").asText();
    }

    private String filed(String projectId, String fullName, String slug) throws Exception {
        return body(call(post("/api/v1/projects/" + projectId + "/candidates"), """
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
        return java.time.LocalDate.now(java.time.ZoneOffset.UTC).toString();
    }
}
