package app.lightmove.api.candidate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.lightmove.api.FixtureJdbc;
import app.lightmove.api.FlowTestSupport;
import app.lightmove.api.IntegrationTest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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

/**
 * V280: the Candidates page filters by where each person stands — yes to every role, to named roles only, asked, a
 * no, or none — with #1478's per-purpose tokens kept for a release; each row carries its consent colour (#1475).
 */
@IntegrationTest
class PoolConsentFilterIntegrationTest extends FlowTestSupport {

    private static final String CONSENT_MODE = """
            {"controllerName":"Meridian Search Partners FZ-LLC","privacyContactEmail":"privacy@meridian.example",
             "noticeUrl":"https://meridian.example/privacy","defaultLawfulBasis":"legitimate_interest",
             "privacyMode":"consent","keepOnFile":true,"keepOnFileMonths":24}""";

    @Autowired @FixtureJdbc JdbcTemplate db;

    private String admin;
    private String position;
    private String kept;
    private String forPosition;
    private String declined;
    private String expired;
    private String cleared;
    private String asked;
    private String objected;
    private String flagged;

    @BeforeEach
    void setUp() throws Exception {
        String address = "leila@" + domain;
        createWorkspace(verifiedUser("Leila Haddad", address), "Filtering Firm");
        admin = login(address);
        call(put("/api/v1/workspace/candidate-privacy"), CONSENT_MODE).andExpect(status().isOk());
        position = mandate("Chief Financial Officer");
        kept = filed("Kept Person", "kept-person");
        forPosition = filed("Position Person", "position-person");
        declined = filed("Declined Person", "declined-person");
        expired = filed("Expired Person", "expired-person");
        record(kept, "{\"purpose\":\"keep_on_file\",\"answer\":\"given\"");
        record(forPosition, "{\"purpose\":\"mandate\",\"projectIds\":[\"" + position + "\"],\"answer\":\"given\"");
        record(declined, "{\"purpose\":\"keep_on_file\",\"answer\":\"declined\"");
        record(expired, "{\"purpose\":\"keep_on_file\",\"answer\":\"given\"");
        db.update("update app_lm_person_consent set valid_until = now() - interval '1 day' where person_id = ?::uuid",
                UUID.fromString(expired));

        cleared = filed("Cleared Person", "cleared-person");
        choose(cleared, """
                {"choice":"all_roles","note":{"kind":"call","body":"Yes to any role."}}""");
        choose(cleared, """
                {"choice":"none","note":{"kind":"general","body":"Recorded on the wrong person."}}""");
        asked = body(call(post("/api/v1/projects/" + position + "/candidates"), """
                {"fullName":"Asked Person","linkedinUrl":"https://www.linkedin.com/in/asked-person/",
                 "emails":[{"value":"asked.person@example.com"}]}""").andExpect(status().isCreated()).andReturn())
                .get("personId").asText();
        call(post("/api/v1/candidates/" + asked + "/consent-requests"), "{}").andExpect(status().isOk());
        objected = filed("Objected Person", "objected-person");
        db.update("update app_lm_person set do_not_contact = true, do_not_contact_source = 'OBJECTED_ON_PRIVACY_PAGE',"
                + " do_not_contact_set_at = now() where id = ?::uuid", UUID.fromString(objected));
        flagged = filed("Flagged Person", "flagged-person");
        db.update("update app_lm_person set do_not_contact = true, do_not_contact_set_at = now() where id = ?::uuid",
                UUID.fromString(flagged));
    }

    @Test
    @DisplayName("each standing is its own token; a yes cleared as a mistake, or run out, is none")
    void filtersByStanding() throws Exception {
        assertThat(idsOf("consent=all_roles")).containsExactly(kept);
        assertThat(idsOf("consent=named_roles")).containsExactly(forPosition);
        assertThat(idsOf("consent=asked")).containsExactly(asked);
        assertThat(idsOf("consent=declined")).as("their objection alone").containsExactly(objected);
        assertThat(idsOf("consent=none")).as("a no row with no objection behind it is no consent")
                .containsExactlyInAnyOrder(expired, cleared, declined, flagged);
        assertThat(idsOf("consent=all_roles&consent=asked")).containsExactlyInAnyOrder(kept, asked);
        assertThat(body(call(get("/api/v1/candidates?consent=forever"), null)
                .andExpect(status().isBadRequest()).andReturn()).get("code").asText()).isEqualTo("VALIDATION_FAILED");
    }

    @Test
    @DisplayName("#1478's per-purpose tokens still answer for a release, each read as the standing it became")
    void olderTokensMapOntoStandings() throws Exception {
        assertThat(idsOf("consent=keep_on_file")).containsExactly(kept);
        assertThat(idsOf("consent=marketing")).containsExactly(kept);
        assertThat(idsOf("consent=mandate")).containsExactly(forPosition);
        assertThat(idsOf("consent=share_with_client")).containsExactly(forPosition);
    }

    @Test
    @DisplayName("each row says its colour: kept on file, for a position, and grey again after a decline")
    void rowsCarryTheirColour() throws Exception {
        Map<String, String> tones = new HashMap<>();
        for (JsonNode row : body(call(get("/api/v1/candidates?size=50"), null).andExpect(status().isOk()).andReturn())
                .get("people")) {
            tones.put(row.get("personId").asText(), row.get("consentTone").asText());
        }
        assertThat(tones).containsEntry(kept, "keep_on_file").containsEntry(forPosition, "for_a_position")
                .containsEntry(declined, "no_consent").containsEntry(expired, "no_consent")
                .containsEntry(objected, "do_not_contact");
        assertThat(tones).as("a colleague's do not contact is no Declined, as the filter reads it")
                .containsEntry(flagged, "no_consent");
    }

    @Test
    @DisplayName("a workspace that only sends notices draws no colour: every row's tone is null")
    void noColourOutsideConsentMode() throws Exception {
        call(put("/api/v1/workspace/candidate-privacy"), CONSENT_MODE.replace("\"privacyMode\":\"consent\"",
                "\"privacyMode\":\"notices\"")).andExpect(status().isOk());
        for (JsonNode row : body(call(get("/api/v1/candidates?size=50"), null).andExpect(status().isOk()).andReturn())
                .get("people")) {
            assertThat(row.get("consentTone").isNull()).isTrue();
        }
    }

    private List<String> idsOf(String query) throws Exception {
        List<String> ids = new ArrayList<>();
        for (JsonNode row : body(call(get("/api/v1/candidates?size=50&" + query), null)
                .andExpect(status().isOk()).andReturn()).get("people")) {
            ids.add(row.get("personId").asText());
        }
        return ids;
    }

    private void record(String person, String opening) throws Exception {
        call(post("/api/v1/candidates/" + person + "/consents/recorded"), opening
                + ",\"answeredOn\":\"" + java.time.LocalDate.now(java.time.ZoneOffset.UTC) + "\",\"channel\":\"phone\"}")
                .andExpect(status().isOk());
    }

    private void choose(String person, String json) throws Exception {
        call(put("/api/v1/candidates/" + person + "/consent"), json).andExpect(status().isOk());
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
}
