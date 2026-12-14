package app.lightmove.api.privacynotice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.lightmove.api.FixtureJdbc;
import app.lightmove.api.FlowTestSupport;
import app.lightmove.api.IntegrationTest;
import app.lightmove.api.candidate.constant.StandardNoticeEdition;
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

/** V285: Uncava's standard privacy notice, the firm's notice until it links its own. */
@IntegrationTest
class HostedPrivacyNoticeIntegrationTest extends FlowTestSupport {

    @Autowired @FixtureJdbc JdbcTemplate db;

    private String admin;
    private String workspace;
    private String noticeKey;

    @BeforeEach
    void setUp() throws Exception {
        String address = "amira@" + domain;
        workspace = createWorkspace(verifiedUser("Amira Saleh", address), "Meridian Search", "AGENCY");
        admin = login(address);
        String standardUrl = body(call(get("/api/v1/workspace/candidate-privacy"), null)
                .andExpect(status().isOk()).andReturn()).get("standardNoticeUrl").asText();
        noticeKey = standardUrl.substring(standardUrl.lastIndexOf('/') + 1);
    }

    @Test
    @DisplayName("anyone can open the firm's notice, written from its own settings, without signing in")
    void opensWithoutASession() throws Exception {
        JsonNode notice = body(mvc.perform(get("/api/v1/privacy/notices/" + noticeKey))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "max-age=300, public"))
                .andReturn());

        assertThat(notice.get("firmName").asText()).isEqualTo("Meridian Search");
        assertThat(notice.get("privacyContactEmail").asText()).isEqualTo("amira@" + domain);
        assertThat(notice.get("agency").asBoolean()).isTrue();
        assertThat(notice.get("lawfulBasis").asText()).isEqualTo("legitimate_interest");
        assertThat(notice.get("retentionMonths").asInt()).isEqualTo(24);
        assertThat(notice.get("edition").asText()).isEqualTo(StandardNoticeEdition.CURRENT);
        assertThat(notice.get("updatedOn").asText()).isNotBlank();
        assertThat(notice.has("replacedBy")).isFalse();

        call(put("/api/v1/workspace/candidate-privacy"), """
                {"controllerName":"Meridian Search Partners FZ-LLC","privacyContactEmail":"privacy@meridian.example",
                 "trackConsent":true}""").andExpect(status().isOk());
        JsonNode changed = body(mvc.perform(get("/api/v1/privacy/notices/" + noticeKey))
                .andExpect(status().isOk()).andReturn());
        assertThat(changed.get("firmName").asText()).isEqualTo("Meridian Search Partners FZ-LLC");
        assertThat(changed.get("privacyContactEmail").asText()).isEqualTo("privacy@meridian.example");
        assertThat(changed.get("trackConsent").asBoolean()).isTrue();
        assertThat(changed.has("jurisdiction")).isFalse();
    }

    @Test
    @DisplayName("a key that names no firm, a malformed one and a deleted firm's all answer the same 404")
    void unknownKeysAreNotFound() throws Exception {
        String other = UUID.randomUUID().toString().replace("-", "");
        assertThat(codeOf(mvc.perform(get("/api/v1/privacy/notices/" + other))
                .andExpect(status().isNotFound()).andReturn())).isEqualTo("NOT_FOUND");
        assertThat(codeOf(mvc.perform(get("/api/v1/privacy/notices/not-a-key"))
                .andExpect(status().isNotFound()).andReturn())).isEqualTo("NOT_FOUND");

        db.update("update app_lm_workspace set status = 'DELETED', deleted_at = now(), purge_after = now() + interval '30 days'"
                + " where id = ?::uuid", workspace);
        assertThat(codeOf(mvc.perform(get("/api/v1/privacy/notices/" + noticeKey))
                .andExpect(status().isNotFound()).andReturn())).isEqualTo("NOT_FOUND");
    }

    @Test
    @DisplayName("once the firm links its own notice, the standard one points there and says nothing else")
    void ownNoticeReplacesIt() throws Exception {
        JsonNode saved = body(call(put("/api/v1/workspace/candidate-privacy"), """
                {"controllerName":"Meridian Search Partners FZ-LLC","privacyContactEmail":"privacy@meridian.example",
                 "noticeUrl":"https://meridian.example/privacy","defaultLawfulBasis":"legitimate_interest"}""")
                .andExpect(status().isOk()).andReturn());
        assertThat(saved.get("usesStandardNotice").asBoolean()).isFalse();
        assertThat(saved.get("noticeUrl").asText()).isEqualTo("https://meridian.example/privacy");

        JsonNode notice = body(mvc.perform(get("/api/v1/privacy/notices/" + noticeKey))
                .andExpect(status().isOk()).andReturn());
        assertThat(notice.get("replacedBy").asText()).isEqualTo("https://meridian.example/privacy");
        assertThat(notice.has("privacyContactEmail")).isFalse();
        assertThat(notice.has("edition")).isFalse();

        JsonNode back = body(call(put("/api/v1/workspace/candidate-privacy"), """
                {"controllerName":"Meridian Search Partners FZ-LLC","privacyContactEmail":"privacy@meridian.example",
                 "noticeUrl":"","defaultLawfulBasis":"legitimate_interest"}""").andExpect(status().isOk()).andReturn());
        assertThat(back.get("usesStandardNotice").asBoolean()).isTrue();
        assertThat(back.get("readyForNotices").asBoolean()).isTrue();
    }

    @Test
    @DisplayName("a person told under the standard notice records its edition")
    void tellingRecordsTheEdition() throws Exception {
        String clientId = body(call(post("/api/v1/clients"), """
                {"customName":"Gulf Retail"}""").andReturn()).get("id").asText();
        String position = body(call(post("/api/v1/projects"), """
                {"clientId":"%s","positionTitle":"Chief Financial Officer"}""".formatted(clientId))
                .andExpect(status().isCreated()).andReturn()).get("id").asText();
        String person = body(call(post("/api/v1/projects/" + position + "/candidates"), """
                {"fullName":"Noor Haddad","linkedinUrl":"https://www.linkedin.com/in/noor-haddad/"}""")
                .andExpect(status().isCreated()).andReturn()).get("personId").asText();

        call(post("/api/v1/candidates/" + person + "/privacy-notice/marked"), """
                {"notifiedOn":"2026-12-01"}""").andExpect(status().isOk());

        assertThat(db.queryForObject("select privacy_notice_version from app_lm_person where id = ?::uuid",
                String.class, person)).isEqualTo(StandardNoticeEdition.CURRENT);
    }

    private ResultActions call(MockHttpServletRequestBuilder request, String content) throws Exception {
        request.header("Authorization", "Bearer " + admin);
        if (content != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(content);
        }
        return mvc.perform(request);
    }
}
