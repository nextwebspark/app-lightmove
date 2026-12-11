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

/** #1479: a workspace's jurisdiction, and the consent mode a UAE one is held in (B13). */
@IntegrationTest
class PrivacyJurisdictionIntegrationTest extends FlowTestSupport {

    private static final String FIRM = """
            "controllerName":"Meridian Search Partners FZ-LLC","privacyContactEmail":"privacy@meridian.example",
            "noticeUrl":"https://meridian.example/privacy\"""";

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
    @DisplayName("a firm in the UAE starts in consent mode, its basis left as it was, before anyone saves Settings")
    void aUaeFirmStartsInConsentMode() throws Exception {
        found("apollo-dubai");

        JsonNode settings = body(call(get("/api/v1/workspace/candidate-privacy"), null)
                .andExpect(status().isOk()).andReturn());
        assertThat(settings.get("jurisdiction").asText()).isEqualTo("uae");
        assertThat(settings.get("consentRequired").asBoolean()).isTrue();
        assertThat(settings.get("privacyMode").asText()).isEqualTo("consent");
        assertThat(settings.get("defaultLawfulBasis").asText())
                .as("consent mode never tells anyone their details are held on their consent").isEqualTo("legitimate_interest");
        assertThat(settings.get("readyForConsent").asBoolean())
                .as("its name, its founder and the standard notice let it ask from the first day").isTrue();
    }

    @Test
    @DisplayName("a jurisdiction that requires consent refuses notices only, and leaves the basis to the firm")
    void consentModeIsHeld() throws Exception {
        found("apollo-dubai");

        assertThat(codeOf(call(put("/api/v1/workspace/candidate-privacy"), "{" + FIRM + """
                ,"defaultLawfulBasis":"legitimate_interest","privacyMode":"notices"}""")
                .andExpect(status().isConflict()).andReturn())).isEqualTo("CONSENT_MODE_REQUIRED");

        JsonNode saved = body(call(put("/api/v1/workspace/candidate-privacy"), "{" + FIRM + """
                ,"defaultLawfulBasis":"contract"}""").andExpect(status().isOk()).andReturn());
        assertThat(saved.get("privacyMode").asText()).isEqualTo("consent");
        assertThat(saved.get("defaultLawfulBasis").asText()).isEqualTo("contract");
        assertThat(saved.get("readyForConsent").asBoolean()).isTrue();
    }

    @Test
    @DisplayName("tracking consent is one switch, held on in the UAE, and renewal is always asked 30 days ahead")
    void trackingIsHeldOnInTheUae() throws Exception {
        found("apollo-dubai");
        assertThat(body(call(get("/api/v1/workspace/candidate-privacy"), null)
                .andExpect(status().isOk()).andReturn()).get("trackConsent").asBoolean()).isTrue();

        assertThat(codeOf(call(put("/api/v1/workspace/candidate-privacy"), "{" + FIRM + """
                ,"defaultLawfulBasis":"legitimate_interest","trackConsent":false}""")
                .andExpect(status().isConflict()).andReturn())).isEqualTo("CONSENT_MODE_REQUIRED");

        JsonNode saved = body(call(put("/api/v1/workspace/candidate-privacy"), "{" + FIRM + """
                ,"defaultLawfulBasis":"legitimate_interest","trackConsent":true,"keepOnFileMonths":36,
                "renewalDaysBefore":7}""").andExpect(status().isOk()).andReturn());
        assertThat(saved.get("trackConsent").asBoolean()).isTrue();
        assertThat(saved.get("privacyMode").asText()).as("the old field still reads for an older client")
                .isEqualTo("consent");
        assertThat(saved.get("keepOnFileMonths").asInt()).as("the firm's own choice of months stays").isEqualTo(36);
        assertThat(saved.get("renewalDaysBefore").asInt()).isEqualTo(30);
        assertThat(db.queryForObject("select privacy_mode from app_lm_workspace_candidate_privacy"
                + " where workspace_id = ?::uuid", String.class, workspace)).isEqualTo("CONSENT");
    }

    @Test
    @DisplayName("the deployment's list is the rule: a held jurisdiction reads as consent mode whatever its row says")
    void heldOnRead() throws Exception {
        found("apollo-dubai");
        db.update("update app_lm_workspace_candidate_privacy set privacy_mode = 'NOTICES' where workspace_id = ?::uuid",
                java.util.UUID.fromString(workspace));

        JsonNode settings = body(call(get("/api/v1/workspace/candidate-privacy"), null)
                .andExpect(status().isOk()).andReturn());
        assertThat(settings.get("privacyMode").asText()).isEqualTo("consent");

        JsonNode left = body(call(put("/api/v1/workspace/candidate-privacy"), """
                {"defaultLawfulBasis":"legitimate_interest","privacyMode":"notices","jurisdiction":"eu"}""")
                .andExpect(status().isOk()).andReturn());
        assertThat(left.get("privacyMode").asText())
                .as("a seeded UAE workspace with no details can leave for the EU").isEqualTo("notices");
    }

    @Test
    @DisplayName("a firm elsewhere chooses its jurisdiction, audited by name, and choosing the UAE needs no details")
    void jurisdictionIsChosen() throws Exception {
        found("apollo-riyadh");
        JsonNode start = body(call(get("/api/v1/workspace/candidate-privacy"), null)
                .andExpect(status().isOk()).andReturn());
        assertThat(start.get("jurisdiction").isNull()).isTrue();
        assertThat(start.get("consentRequired").asBoolean()).isFalse();

        assertThat(body(call(put("/api/v1/workspace/candidate-privacy"), """
                {"defaultLawfulBasis":"legitimate_interest","jurisdiction":"atlantis"}""")
                .andExpect(status().isBadRequest()).andReturn()).get("code").asText()).isEqualTo("VALIDATION_FAILED");

        JsonNode uae = body(call(put("/api/v1/workspace/candidate-privacy"), """
                {"defaultLawfulBasis":"consent","privacyMode":"consent","jurisdiction":"uae_difc"}""")
                .andExpect(status().isOk()).andReturn());
        assertThat(uae.get("consentRequired").asBoolean()).isTrue();

        JsonNode eu = body(call(put("/api/v1/workspace/candidate-privacy"), "{" + FIRM + """
                ,"defaultLawfulBasis":"legitimate_interest","privacyMode":"notices","jurisdiction":"eu"}""")
                .andExpect(status().isOk()).andReturn());
        assertThat(eu.get("jurisdiction").asText()).isEqualTo("eu");
        assertThat(eu.get("consentRequired").asBoolean()).isFalse();
        assertThat(db.queryForList("select metadata ->> 'changed' from app_lm_audit_event where workspace_id = ?::uuid"
                + " and metadata ->> 'section' = 'candidatePrivacy' order by id", String.class, workspace))
                .containsExactly("controllerName,privacyContactEmail,defaultLawfulBasis,trackConsent,jurisdiction",
                        "controllerName,privacyContactEmail,noticeUrl,defaultLawfulBasis,trackConsent,jurisdiction");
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

        call(put("/api/v1/workspace/candidate-privacy"), "{" + FIRM + """
                ,"defaultLawfulBasis":"legitimate_interest"}""").andExpect(status().isOk());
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
