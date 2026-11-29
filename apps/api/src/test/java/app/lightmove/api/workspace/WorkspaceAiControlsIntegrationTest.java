package app.lightmove.api.workspace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.lightmove.api.FixtureJdbc;
import app.lightmove.api.FlowTestSupport;
import app.lightmove.api.IntegrationTest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;

/** #922: what the AI may do with a workspace's people is the workspace's choice; inferring a demographic is none. */
@IntegrationTest
class WorkspaceAiControlsIntegrationTest extends FlowTestSupport {

    @Autowired @FixtureJdbc JdbcTemplate jdbc;

    @Test
    @DisplayName("a workspace founded since V216 starts with both AI switches off, and no inference switch exists")
    void aNewWorkspaceStartsWithEverySwitchOff() throws Exception {
        String alok = "alok@" + domain;
        createWorkspace(verifiedUser("Alok Kumar", alok), "Careful Firm");

        mvc.perform(get("/api/v1/workspace").header("Authorization", "Bearer " + login(alok)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.aiControls.draftAssessments").value(false))
                .andExpect(jsonPath("$.aiControls.enrichAutomatically").value(false))
                .andExpect(jsonPath("$.aiControls.inferGender").doesNotExist())
                .andExpect(jsonPath("$.aiControls.inferNationality").doesNotExist());
    }

    @Test
    @DisplayName("an admin turns a switch on, the change is on the record, and the same choice records nothing")
    void anAdminChangesTheSwitchesOnTheRecord() throws Exception {
        String alok = "alok@" + domain;
        String workspaceId = createWorkspace(verifiedUser("Alok Kumar", alok), "Switching Firm");
        String admin = login(alok);

        changeAiControls(admin, true, true)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.aiControls.draftAssessments").value(true))
                .andExpect(jsonPath("$.aiControls.enrichAutomatically").value(true));
        changeAiControls(admin, true, true).andExpect(status().isOk());

        assertThat(changesRecordedIn(workspaceId)).hasSize(1);
        Map<String, Object> change = changesRecordedIn(workspaceId).getFirst();
        assertThat(change.get("draftAssessments")).isEqualTo("on");
        assertThat(change.get("enrichAutomatically")).isEqualTo("on");
    }

    @Test
    @DisplayName("a save still naming an inference switch is refused on that field, and clears nothing")
    void anInferenceSwitchIsRefused() throws Exception {
        String alok = "alok@" + domain;
        String workspaceId = createWorkspace(verifiedUser("Alok Kumar", alok), "Stale Tab Firm");
        String admin = login(alok);
        String recorded = jdbc.queryForObject("""
                INSERT INTO app_lm_person (workspace_id, full_name, gender, nationality, source, created_by)
                SELECT id, 'Recorded Person', 'MALE', 'Saudi', 'MANUAL', created_by FROM app_lm_workspace
                WHERE id = ?::uuid
                RETURNING id::text
                """, String.class, workspaceId);

        mvc.perform(put("/api/v1/workspace/ai-controls")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"inferGender":false,"inferNationality":false,"draftAssessments":true,
                                 "enrichAutomatically":false}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors.inferGender").exists());

        assertThat(changesRecordedIn(workspaceId)).isEmpty();
        assertThat(jdbc.queryForMap("SELECT gender, nationality FROM app_lm_person WHERE id = ?::uuid", recorded))
                .containsEntry("gender", "MALE").containsEntry("nationality", "Saudi");
    }

    @Test
    @DisplayName("members and client representatives may not change the switches, though every staff member reads them")
    void refusedForMemberAndClient() throws Exception {
        String alok = "alok@" + domain;
        createWorkspace(verifiedUser("Alok Kumar", alok), "Guarded AI Firm");
        String admin = login(alok);
        inviteAndAccept(admin, "Sara Al-Mansour", "sara@" + domain, "MEMBER");
        String client = clientRepresentative(admin, "Rana Client", "rana@client-" + domain);
        String member = login("sara@" + domain);

        changeAiControls(member, true, true).andExpect(status().isForbidden());
        changeAiControls(client, true, true).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/workspace").header("Authorization", "Bearer " + member))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.aiControls.draftAssessments").value(false));
    }

    private ResultActions changeAiControls(String bearerToken, boolean draftAssessments, boolean enrichAutomatically)
            throws Exception {
        return mvc.perform(put("/api/v1/workspace/ai-controls")
                .header("Authorization", "Bearer " + bearerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"draftAssessments":%s,"enrichAutomatically":%s}"""
                        .formatted(draftAssessments, enrichAutomatically)));
    }

    private List<Map<String, Object>> changesRecordedIn(String workspaceId) {
        return jdbc.queryForList("""
                SELECT event.metadata ->> 'draftAssessments' AS "draftAssessments",
                       event.metadata ->> 'enrichAutomatically' AS "enrichAutomatically"
                FROM app_lm_audit_event event
                WHERE event.event_type = 'WORKSPACE_UPDATED' AND event.workspace_id = ?::uuid
                  AND event.metadata ->> 'section' = 'aiControls'
                ORDER BY event.occurred_at, event.id
                """, workspaceId);
    }
}
