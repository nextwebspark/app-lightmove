package app.lightmove.api.language;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.lightmove.api.FixtureJdbc;
import app.lightmove.api.FlowTestSupport;
import app.lightmove.api.IntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@IntegrationTest
class LanguageIntegrationTest extends FlowTestSupport {

    @Autowired @FixtureJdbc JdbcTemplate jdbc;

    @Test
    @DisplayName("the languages a person may pick are public, English first, each with its own name and status")
    void languagesArePublic() throws Exception {
        mvc.perform(get("/api/v1/languages"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.languages[0].code").value("en"))
                .andExpect(jsonPath("$.languages[0].name").value("English"))
                .andExpect(jsonPath("$.languages[0].status").value("OFFERED"))
                .andExpect(jsonPath("$.languages[?(@.code == 'de')].name").value("Deutsch"));
    }

    @Test
    @DisplayName("a member who chose no language follows the workspace's, and one who chose their own keeps it")
    void resolution() throws Exception {
        String alok = "alok@" + domain;
        String sara = "sara@" + domain;
        createWorkspace(verifiedUser("Alok Kumar", alok), "Sprachen Firm");
        String admin = login(alok);
        inviteAndAccept(admin, "Sara Al-Mansour", sara, "MEMBER");

        mvc.perform(putLanguage(admin, "{\"language\":\"de\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.language").value("de"));
        mvc.perform(patchProfile(login(alok), "{\"fullName\":\"Alok Kumar\",\"language\":\"fr\"}"))
                .andExpect(status().isOk());

        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + login(sara)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.language.effective").value("de"))
                .andExpect(jsonPath("$.language.own").doesNotExist())
                .andExpect(jsonPath("$.language.workspace").value("de"));
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + login(alok)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.language.effective").value("fr"))
                .andExpect(jsonPath("$.language.own").value("fr"))
                .andExpect(jsonPath("$.language.workspace").value("de"));

        mvc.perform(putLanguage(admin, "{\"language\":null}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.language").value("en"));
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + login(sara)))
                .andExpect(jsonPath("$.language.effective").value("en"));
    }

    @Test
    @DisplayName("the workspace's language is an admin's to change, audited, and must be one on offer")
    void workspaceLanguageIsAnAdminsChoice() throws Exception {
        String alok = "alok@" + domain;
        String sara = "sara@" + domain;
        createWorkspace(verifiedUser("Alok Kumar", alok), "Langue Firm");
        String admin = login(alok);
        inviteAndAccept(admin, "Sara Al-Mansour", sara, "MEMBER");

        mvc.perform(putLanguage(login(sara), "{\"language\":\"fr\"}"))
                .andExpect(status().isForbidden());
        MvcResult refused = mvc.perform(putLanguage(admin, "{\"language\":\"ar\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.language").exists())
                .andReturn();
        assertThat(codeOf(refused)).isEqualTo("VALIDATION_FAILED");

        mvc.perform(putLanguage(admin, "{\"language\":\"fr\"}")).andExpect(status().isOk());

        assertThat(jdbc.queryForObject("""
                select count(*) from app_lm_audit_event where event_type = 'WORKSPACE_UPDATED'
                 and metadata ->> 'section' = 'language' and metadata ->> 'languageFrom' = 'en'
                 and metadata ->> 'languageTo' = 'fr'
                 and workspace_id = (select workspace_id from app_lm_workspace_member m join app_lm_user u
                                      on u.id = m.user_id where u.email = ?)""", Integer.class, alok))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("a person's stored language that names none on offer reads as not chosen")
    void anUnofferedStoredLanguageIsNotChosen() throws Exception {
        String alok = "alok@" + domain;
        createWorkspace(verifiedUser("Alok Kumar", alok), "Arabic Firm");
        jdbc.update("UPDATE app_lm_user SET language = 'ar' WHERE email = ?", alok);

        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + login(alok)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.language.effective").value("en"))
                .andExpect(jsonPath("$.language.own").doesNotExist());
    }

    @Test
    @DisplayName("a workspace whose stored language is no longer shown reads as English on its settings")
    void anUnofferedWorkspaceLanguageReadsAsEnglish() throws Exception {
        String alok = "alok@" + domain;
        createWorkspace(verifiedUser("Alok Kumar", alok), "Hidden Firm");
        String admin = login(alok);
        jdbc.update("""
                UPDATE app_lm_workspace SET language = 'ar' WHERE id = (select workspace_id from app_lm_workspace_member m
                 join app_lm_user u on u.id = m.user_id where u.email = ?)""", alok);

        mvc.perform(get("/api/v1/workspace").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.language").value("en"));
    }

    private MockHttpServletRequestBuilder putLanguage(String token, String body) {
        return put("/api/v1/workspace/language")
                .with(csrf())
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }

    private MockHttpServletRequestBuilder patchProfile(String token, String body) {
        return patch("/api/v1/auth/me")
                .with(csrf())
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }
}
