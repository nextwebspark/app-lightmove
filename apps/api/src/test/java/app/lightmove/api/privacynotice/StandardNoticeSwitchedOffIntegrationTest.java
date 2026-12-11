package app.lightmove.api.privacynotice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.lightmove.api.FixtureJdbc;
import app.lightmove.api.FlowTestSupport;
import app.lightmove.api.IntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import tools.jackson.databind.JsonNode;

/** Until counsel signs off its text the standard notice stays off (V285), and a firm needs its own link to send notices. */
@IntegrationTest
@TestPropertySource(properties = "lightmove.data-protection.standard-notice=false")
class StandardNoticeSwitchedOffIntegrationTest extends FlowTestSupport {

    @Autowired @FixtureJdbc JdbcTemplate db;

    @Test
    @DisplayName("switched off, no firm is told under the standard notice and its page opens nothing")
    void aFirmNeedsItsOwnLink() throws Exception {
        String address = "omar@" + domain;
        String workspace = createWorkspace(verifiedUser("Omar Haddad", address), "Gulf Executive Search");
        String admin = login(address);

        JsonNode founded = body(mvc.perform(get("/api/v1/workspace/candidate-privacy")
                .header("Authorization", "Bearer " + admin)).andExpect(status().isOk()).andReturn());
        assertThat(founded.get("usesStandardNotice").asBoolean()).isFalse();
        assertThat(founded.get("standardNoticeUrl").isNull()).isTrue();
        assertThat(founded.get("readyForNotices").asBoolean()).isFalse();

        JsonNode named = body(mvc.perform(put("/api/v1/workspace/candidate-privacy")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"controllerName":"Gulf Executive Search LLC","privacyContactEmail":"privacy@gulf.example",
                                 "noticeUrl":"","defaultLawfulBasis":"legitimate_interest"}"""))
                .andExpect(status().isOk()).andReturn());
        assertThat(named.get("readyForNotices").asBoolean()).isFalse();

        String key = db.queryForObject("select privacy_notice_key from app_lm_workspace where id = ?::uuid",
                String.class, workspace);
        mvc.perform(get("/api/v1/privacy/notices/" + key)).andExpect(status().isNotFound());
    }
}
