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

/** #1478: the Candidates page filters by a consent in force, and each row carries its consent colour (#1475). */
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
    }

    @Test
    @DisplayName("a consent in force, for a purpose or none at all; one past its date is not in force")
    void filtersByConsentInForce() throws Exception {
        assertThat(idsOf("consent=keep_on_file")).containsExactly(kept);
        assertThat(idsOf("consent=mandate")).containsExactly(forPosition);
        assertThat(idsOf("consent=keep_on_file&consent=mandate")).containsExactlyInAnyOrder(kept, forPosition);
        assertThat(idsOf("consent=none")).containsExactlyInAnyOrder(declined, expired);
        assertThat(body(call(get("/api/v1/candidates?consent=forever"), null)
                .andExpect(status().isBadRequest()).andReturn()).get("code").asText()).isEqualTo("VALIDATION_FAILED");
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
                .containsEntry(declined, "no_consent").containsEntry(expired, "no_consent");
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
