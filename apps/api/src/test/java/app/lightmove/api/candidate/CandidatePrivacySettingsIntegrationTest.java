package app.lightmove.api.candidate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.lightmove.api.ApolloUniverse;
import app.lightmove.api.FixtureJdbc;
import app.lightmove.api.FlowTestSupport;
import app.lightmove.api.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;

/** Settings → Data & retention → Candidate privacy since V286: a name, a contact, a notice and one consent switch. */
@IntegrationTest
class CandidatePrivacySettingsIntegrationTest extends FlowTestSupport {

    private static final String FIRM = """
            "controllerName":"Meridian Search Partners FZ-LLC","privacyContactEmail":"privacy@meridian.example\"""";

    @Autowired @FixtureJdbc JdbcTemplate db;

    private String admin;
    private String workspace;

    @BeforeEach
    void seedUniverse() {
        ApolloUniverse universe = new ApolloUniverse(db);
        universe.reset();
        universe.company("apollo-dubai", "Meridian Dubai").country("United Arab Emirates").city("Dubai").insert();
        universe.company("apollo-riyadh", "Meridian Riyadh").country("Saudi Arabia").city("Riyadh").insert();
    }

    @Test
    @DisplayName("a firm anywhere, the UAE included, starts on legitimate interests with consent tracking left to it")
    void everyFirmStartsTheSame() throws Exception {
        found("apollo-dubai");

        JsonNode settings = body(call(get("/api/v1/workspace/candidate-privacy"), null)
                .andExpect(status().isOk()).andReturn());
        assertThat(settings.get("defaultLawfulBasis").asText()).isEqualTo("legitimate_interest");
        assertThat(settings.get("trackConsent").asBoolean()).isFalse();
        assertThat(settings.has("jurisdiction")).isFalse();
        assertThat(settings.get("readyForNotices").asBoolean())
                .as("its name, its founder and the standard notice let it tell people from the first day").isTrue();
    }

    @Test
    @DisplayName("tracking consent is one switch, and renewal is always asked 30 days ahead")
    void trackingIsOneSwitch() throws Exception {
        found("apollo-riyadh");

        JsonNode saved = body(call(put("/api/v1/workspace/candidate-privacy"), "{" + FIRM + """
                ,"trackConsent":true,"keepOnFileMonths":36,"renewalDaysBefore":7}""")
                .andExpect(status().isOk()).andReturn());
        assertThat(saved.get("trackConsent").asBoolean()).isTrue();
        assertThat(saved.get("privacyMode").asText()).as("the old field still reads for an older client")
                .isEqualTo("consent");
        assertThat(saved.get("keepOnFileMonths").asInt()).as("the firm's own choice of months stays").isEqualTo(36);
        assertThat(saved.get("renewalDaysBefore").asInt()).isEqualTo(30);

        JsonNode off = body(call(put("/api/v1/workspace/candidate-privacy"), "{" + FIRM + """
                ,"trackConsent":false}""").andExpect(status().isOk()).andReturn());
        assertThat(off.get("trackConsent").asBoolean()).as("no jurisdiction holds it on").isFalse();
    }

    @Test
    @DisplayName("the default basis is always legitimate interests, and what a page left open from before sends is ignored")
    void theBasisIsFixed() throws Exception {
        found("apollo-riyadh");

        JsonNode saved = body(call(put("/api/v1/workspace/candidate-privacy"), "{" + FIRM + """
                ,"defaultLawfulBasis":"contract","jurisdiction":"uae"}""").andExpect(status().isOk()).andReturn());
        assertThat(saved.get("defaultLawfulBasis").asText()).isEqualTo("legitimate_interest");
        assertThat(saved.get("trackConsent").asBoolean()).isFalse();
        assertThat(db.queryForList("select metadata ->> 'changed' from app_lm_audit_event where workspace_id = ?::uuid"
                + " and metadata ->> 'section' = 'candidatePrivacy' order by id", String.class, workspace))
                .containsExactly("controllerName,privacyContactEmail");
    }

    @Test
    @DisplayName("tracking turns on only once the firm can tell people, and a firm already tracking keeps saving")
    void trackingTurnsOnOnlyWhenReady() throws Exception {
        found("apollo-dubai");
        db.update("update app_lm_workspace_candidate_privacy set privacy_contact_email = null where workspace_id = ?::uuid",
                workspace);

        call(put("/api/v1/workspace/candidate-privacy"), """
                {"controllerName":"Meridian Search Partners FZ-LLC","trackConsent":true}""")
                .andExpect(status().isConflict());

        db.update("update app_lm_workspace_candidate_privacy set track_consent = true where workspace_id = ?::uuid",
                workspace);
        JsonNode saved = body(call(put("/api/v1/workspace/candidate-privacy"), """
                {"controllerName":"Meridian Holdings FZ-LLC","trackConsent":true}""")
                .andExpect(status().isOk()).andReturn());
        assertThat(saved.get("controllerName").asText()).isEqualTo("Meridian Holdings FZ-LLC");
        assertThat(saved.get("trackConsent").asBoolean()).isTrue();
    }

    @Test
    @DisplayName("an own link saved before versions were automatic gets one on the next save, even with nothing changed")
    void anUnversionedLinkGetsAVersion() throws Exception {
        found("apollo-riyadh");
        call(put("/api/v1/workspace/candidate-privacy"), "{" + FIRM + "}").andExpect(status().isOk());
        db.update("update app_lm_workspace_candidate_privacy set notice_url = 'https://meridian.example/privacy'"
                + " where workspace_id = ?::uuid", workspace);
        assertThat(body(call(get("/api/v1/workspace/candidate-privacy"), null).andReturn())
                .get("noticeVersion").isNull()).isTrue();

        JsonNode saved = body(call(put("/api/v1/workspace/candidate-privacy"), "{" + FIRM + """
                ,"noticeUrl":"https://meridian.example/privacy"}""").andExpect(status().isOk()).andReturn());
        assertThat(saved.get("noticeVersion").asText()).matches("\\d{4}-\\d{2}-\\d{2}");
        assertThat(db.queryForObject("select metadata ->> 'changed' from app_lm_audit_event where workspace_id = ?::uuid"
                + " and metadata ->> 'section' = 'candidatePrivacy' order by id desc limit 1", String.class, workspace))
                .isEqualTo("noticeVersion");
    }

    @Test
    @DisplayName("a new own link records a version named by its day, and going back to the standard notice records none")
    void anOwnLinkRecordsItsVersion() throws Exception {
        found("apollo-riyadh");

        JsonNode first = body(call(put("/api/v1/workspace/candidate-privacy"), "{" + FIRM + """
                ,"noticeUrl":"https://meridian.example/privacy"}""").andExpect(status().isOk()).andReturn());
        assertThat(first.get("usesStandardNotice").asBoolean()).isFalse();
        String day = first.get("noticeVersion").asText();
        assertThat(day).matches("\\d{4}-\\d{2}-\\d{2}");

        JsonNode second = body(call(put("/api/v1/workspace/candidate-privacy"), "{" + FIRM + """
                ,"noticeUrl":"https://meridian.example/privacy-2026"}""").andExpect(status().isOk()).andReturn());
        assertThat(second.get("noticeUrl").asText()).as("a published link stays editable")
                .isEqualTo("https://meridian.example/privacy-2026");
        assertThat(second.get("noticeVersion").asText()).isEqualTo(day + "-2");

        JsonNode unchanged = body(call(put("/api/v1/workspace/candidate-privacy"), "{" + FIRM + """
                ,"noticeUrl":"https://meridian.example/privacy-2026","trackConsent":true}""")
                .andExpect(status().isOk()).andReturn());
        assertThat(unchanged.get("noticeVersion").asText()).as("the same link is the same version").isEqualTo(day + "-2");

        JsonNode standard = body(call(put("/api/v1/workspace/candidate-privacy"), "{" + FIRM + """
                ,"noticeUrl":""}""").andExpect(status().isOk()).andReturn());
        assertThat(standard.get("usesStandardNotice").asBoolean()).isTrue();
        assertThat(standard.get("noticeVersion").isNull()).isTrue();
        assertThat(db.queryForObject("select count(*) from app_lm_workspace_privacy_notice_version"
                + " where workspace_id = ?::uuid", Integer.class, workspace)).isEqualTo(2);
        assertThat(db.queryForList("select metadata ->> 'noticeVersion' from app_lm_audit_event"
                + " where workspace_id = ?::uuid and metadata ->> 'noticeVersion' is not null order by id",
                String.class, workspace)).containsExactly(day, day + "-2");
    }

    @Test
    @DisplayName("a new firm is named after its workspace, its founder the privacy contact, and the standard notice its notice")
    void aNewFirmStartsNamed() throws Exception {
        found("apollo-riyadh");
        JsonNode start = body(call(get("/api/v1/workspace/candidate-privacy"), null)
                .andExpect(status().isOk()).andReturn());
        assertThat(start.get("controllerName").asText()).isEqualTo("Meridian Riyadh");
        assertThat(start.get("privacyContactEmail").asText()).isEqualTo("leila@" + domain);
        assertThat(start.get("noticeUrl").isNull()).isTrue();
        assertThat(start.get("usesStandardNotice").asBoolean()).isTrue();
        assertThat(start.get("standardNoticeUrl").asText()).matches("https?://.+/privacy-notice/[0-9a-f]{32}");
        assertThat(start.get("readyForNotices").asBoolean()).as("the standard notice is its notice").isTrue();

        call(patch("/api/v1/onboarding/workspace"), """
                {"mode":"COMPANY","name":"Meridian Search Partners"}""").andExpect(status().isOk());
        assertThat(body(call(get("/api/v1/workspace/candidate-privacy"), null).andReturn())
                .get("controllerName").asText()).as("signup's Back renames a name nobody changed")
                .isEqualTo("Meridian Search Partners");

        call(put("/api/v1/workspace/candidate-privacy"), "{" + FIRM + "}").andExpect(status().isOk());
        call(patch("/api/v1/onboarding/workspace"), """
                {"mode":"COMPANY","name":"Meridian Again"}""").andExpect(status().isOk());
        assertThat(body(call(get("/api/v1/workspace/candidate-privacy"), null).andReturn())
                .get("controllerName").asText()).as("a name an admin saved stays theirs")
                .isEqualTo("Meridian Search Partners FZ-LLC");
    }

    private void found(String apolloAccountId) throws Exception {
        String address = "leila@" + domain;
        String token = verifiedUser("Leila Haddad", address);
        JsonNode created = body(mvc.perform(post("/api/v1/onboarding/workspace")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"mode":"COMPANY","name":"Meridian","apolloAccountId":"%s"}""".formatted(apolloAccountId)))
                .andExpect(status().isCreated()).andReturn());
        workspace = created.at("/workspace/id").asText();
        admin = login(address);
    }

    private ResultActions call(MockHttpServletRequestBuilder request, String json) throws Exception {
        request.header("Authorization", "Bearer " + admin);
        if (json != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(json);
        }
        return mvc.perform(request);
    }
}
