package app.lightmove.api.retention;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.lightmove.api.FixtureJdbc;
import app.lightmove.api.FlowTestSupport;
import app.lightmove.api.IntegrationTest;
import app.lightmove.api.core.audit.constant.PersonErasureReason;
import app.lightmove.api.retention.service.NeverContactedErasure;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;

/**
 * #1490 (B2, E1): someone held without consent and never contacted is erased six months after they were added, or
 * after the last position they were on was archived — unless anything says they matter: a live position, a
 * restriction, do not contact, an admin's keep however old, a consent, a notice, an email either way, a meeting, a
 * call that reached them. An answer cleared as recorded by mistake (V280) was never an answer. The daily pass erases only
 * where the workspace's admin switched it on (V282); otherwise only an admin's Delete does.
 */
@IntegrationTest
class NeverContactedErasureIntegrationTest extends FlowTestSupport {

    @Autowired @FixtureJdbc JdbcTemplate db;
    @Autowired NeverContactedErasure pass;

    private String admin;
    private String adminId;
    private String workspaceId;

    @Test
    @DisplayName("grey and never contacted for six months goes; anyone touched, kept, live or restricted stays")
    void onlyTheNeverContactedGo() throws Exception {
        firm("Quiet Firm");
        switchAutoErase(true);
        String archived = mandate("Chief Financial Officer");
        String live = mandate("Chief Operating Officer");
        String recent = mandate("Chief Risk Officer");
        String grey = person(archived, "Gala Grey", "gala-grey");
        String rangOut = person(archived, "Rafi Rangout", "rafi-rangout");
        String young = person(archived, "Yusuf Young", "yusuf-young");
        String onLive = person(live, "Lina Live", "lina-live");
        String onRecent = person(recent, "Rana Recent", "rana-recent");
        String restricted = person(archived, "Rami Restricted", "rami-restricted");
        String kept = person(archived, "Karim Kept", "karim-kept");
        String consented = person(archived, "Celia Consent", "celia-consent");
        String notified = person(archived, "Nora Notified", "nora-notified");
        String emailed = person(archived, "Emad Emailed", "emad-emailed");
        String called = person(archived, "Cyrus Called", "cyrus-called");
        String objected = person(archived, "Omar Objected", "omar-objected");
        String cleared = person(archived, "Clara Cleared", "clara-cleared");
        String declined = person(archived, "Dina Declined", "dina-declined");
        db.update("update app_lm_project set archived_at = now() - interval '7 months', archived_by = ?::uuid"
                + " where id = ?::uuid", adminId, archived);
        db.update("update app_lm_project set archived_at = now() - interval '1 month', archived_by = ?::uuid"
                + " where id = ?::uuid", adminId, recent);
        db.update("update app_lm_person set created_at = now() - interval '7 months' where workspace_id = ?::uuid",
                workspaceId);
        db.update("update app_lm_person set created_at = now() - interval '5 months' where id = ?::uuid", young);
        db.update("update app_lm_person set processing_restricted = true, processing_restricted_reason = 'Request',"
                + " processing_restricted_at = now() where id = ?::uuid", restricted);
        db.update("update app_lm_person set retention_kept_at = now() - interval '2 years' where id = ?::uuid", kept);
        db.update("update app_lm_person set privacy_notified_at = now() - interval '6 months',"
                + " privacy_notice_channel = 'MARKED_BY_HAND' where id = ?::uuid", notified);
        db.update("update app_lm_person set do_not_contact = true, do_not_contact_reason = 'Asked us to stop',"
                + " do_not_contact_set_at = now() where id = ?::uuid", objected);
        db.update("""
                insert into app_lm_person_consent (workspace_id, person_id, purpose, status, answered_at, answered_via)
                values (?::uuid, ?::uuid, 'KEEP_ON_FILE', 'GIVEN', now() - interval '7 months', 'BY_HAND')""",
                workspaceId, consented);
        answeredByHand(cleared, "GIVEN", "CLEARED");
        answeredByHand(declined, "DECLINED");
        note(rangOut, "CALL", "NO_ANSWER");
        note(called, "CALL", "CONNECTED");
        String candidate = db.queryForObject("select id::text from app_lm_project_candidate where person_id = ?::uuid",
                String.class, emailed);
        db.update("""
                insert into app_lm_outreach_message (workspace_id, project_id, person_id, candidate_id, direction, kind,
                    status, sender_user_id, sent_at)
                values (?::uuid, ?::uuid, ?::uuid, ?::uuid, 'OUTBOUND', 'MANUAL', 'SENT', ?::uuid,
                        now() - interval '7 months')""", workspaceId, archived, emailed, candidate, adminId);

        int erased = pass.eraseAt(Instant.now());

        assertThat(remaining(List.of(grey, rangOut))).as("grey and never reached").isEmpty();
        assertThat(remaining(List.of(cleared))).as("a yes cleared as a mistake was never an answer").isEmpty();
        assertThat(remaining(List.of(young, onLive, onRecent, restricted, kept, consented, notified, emailed, called,
                objected, declined))).hasSize(11);
        assertThat(erased).isEqualTo(3);
        assertThat(db.queryForList("select metadata ->> 'reason' from app_lm_audit_event"
                + " where event_type = 'PERSON_ERASED' and workspace_id = ?::uuid", String.class, workspaceId))
                .containsOnly(PersonErasureReason.NEVER_CONTACTED.value()).hasSize(3);
        assertThat(db.queryForObject("select count(*) from app_lm_audit_event where event_type = 'PERSON_ERASED'"
                + " and workspace_id = ?::uuid and actor_user_id is not null", Long.class, workspaceId)).isZero();
        assertThat(db.queryForObject("select count(*) from app_lm_workspace_suppression where workspace_id = ?::uuid",
                Long.class, workspaceId)).as("passing a period is no objection").isZero();
        assertThat(pass.eraseAt(Instant.now())).as("a second pass finds nobody new").isZero();
    }

    @Test
    @DisplayName("a deleted workspace is left to its purge")
    void aDeletedWorkspaceIsSkipped() throws Exception {
        firm("Deleted Firm");
        switchAutoErase(true);
        String archived = mandate("Group Treasurer");
        String grey = person(archived, "Dalia Deleted", "dalia-deleted");
        db.update("update app_lm_project set archived_at = now() - interval '7 months', archived_by = ?::uuid"
                + " where id = ?::uuid", adminId, archived);
        db.update("update app_lm_person set created_at = now() - interval '7 months' where id = ?::uuid", grey);
        db.update("update app_lm_workspace set status = 'DELETED', deleted_at = now(),"
                + " purge_after = now() + interval '30 days' where id = ?::uuid", workspaceId);

        pass.eraseAt(Instant.now());

        assertThat(remaining(List.of(grey))).hasSize(1);
    }

    @Test
    @DisplayName("off until an admin switches it on: the pass erases nobody, and Delete erases only as many as asked")
    void nobodyGoesUntilAnAdminChooses() throws Exception {
        firm("Careful Firm");
        String archived = mandate("Head of Audit");
        List<String> grey = List.of(person(archived, "Ghada Grey", "ghada-grey"),
                person(archived, "Gabi Grey", "gabi-grey"), person(archived, "Gil Grey", "gil-grey"));
        db.update("update app_lm_project set archived_at = now() - interval '7 months', archived_by = ?::uuid"
                + " where id = ?::uuid", adminId, archived);
        db.update("update app_lm_person set created_at = now() - interval '7 months' where workspace_id = ?::uuid",
                workspaceId);
        assertThat(retention().get("neverContactedAutoErase").asBoolean()).isFalse();

        assertThat(pass.eraseAt(Instant.now())).isZero();
        assertThat(remaining(grey)).hasSize(3);
        JsonNode due = body(mvc.perform(get("/api/v1/workspace/retention/never-contacted")
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andReturn());
        assertThat(due.get("months").asInt()).isEqualTo(6);
        assertThat(due.get("total").asLong()).isEqualTo(3);

        JsonNode erased = eraseNow(2);
        assertThat(erased.get("erased").asInt()).isEqualTo(2);
        assertThat(erased.get("remaining").asLong()).isEqualTo(1);
        assertThat(remaining(grey)).hasSize(1);
        assertThat(db.queryForList("select actor_user_id::text from app_lm_audit_event where event_type = 'PERSON_ERASED'"
                + " and workspace_id = ?::uuid and metadata ->> 'reason' = ?", String.class, workspaceId,
                PersonErasureReason.NEVER_CONTACTED.value())).as("under the admin's name").containsOnly(adminId)
                .hasSize(2);
        mvc.perform(post("/api/v1/workspace/retention/never-contacted/erase")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"limit\":26}"))
                .andExpect(status().isBadRequest());

        assertThat(switchAutoErase(true).get("neverContactedAutoErase").asBoolean()).isTrue();
        assertThat(db.queryForObject("select count(*) from app_lm_audit_event where event_type = 'WORKSPACE_UPDATED'"
                + " and workspace_id = ?::uuid and metadata ->> 'dailyDeletion' = 'on'", Long.class,
                workspaceId)).isEqualTo(1);
        assertThat(pass.eraseAt(Instant.now())).isEqualTo(1);
        assertThat(remaining(grey)).isEmpty();
    }

    private JsonNode retention() throws Exception {
        return body(mvc.perform(get("/api/v1/workspace/retention").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andReturn());
    }

    private JsonNode switchAutoErase(boolean autoErase) throws Exception {
        return body(mvc.perform(put("/api/v1/workspace/retention/never-contacted")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"autoErase\":%s}".formatted(autoErase)))
                .andExpect(status().isOk())
                .andReturn());
    }

    private JsonNode eraseNow(int limit) throws Exception {
        return body(mvc.perform(post("/api/v1/workspace/retention/never-contacted/erase")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"limit\":%d}".formatted(limit)))
                .andExpect(status().isOk())
                .andReturn());
    }

    /** A keep-on-file answer recorded by hand, seven months ago, through each status in turn; the last one stands. */
    private void answeredByHand(String personId, String... statuses) {
        String consentId = db.queryForObject("""
                insert into app_lm_person_consent (workspace_id, person_id, purpose, status, answered_at, answered_via)
                values (?::uuid, ?::uuid, 'KEEP_ON_FILE', ?, now() - interval '7 months', 'BY_HAND')
                returning id::text""", String.class, workspaceId, personId, statuses[statuses.length - 1]);
        for (int at = 0; at < statuses.length; at++) {
            db.update("""
                    insert into app_lm_person_consent_event (workspace_id, person_id, consent_id, action, status, via,
                        actor_user_id, occurred_at)
                    values (?::uuid, ?::uuid, ?::uuid, 'RECORDED', ?, 'BY_HAND', ?::uuid,
                            now() - interval '7 months' + ? * interval '1 day')""",
                    workspaceId, personId, consentId, statuses[at], adminId, at);
        }
    }

    private void note(String personId, String kind, String outcome) {
        db.update("""
                insert into app_lm_person_note (workspace_id, person_id, kind, body, author_user_id, outcome, created_at)
                values (?::uuid, ?::uuid, ?, '', ?::uuid, ?, now() - interval '7 months')""",
                workspaceId, personId, kind, adminId, outcome);
    }

    private List<String> remaining(List<String> personIds) {
        return db.queryForList("select id::text from app_lm_person where id::text = any (?)", String.class,
                (Object) personIds.toArray(String[]::new));
    }

    private String person(String projectId, String fullName, String slug) throws Exception {
        return body(mvc.perform(post("/api/v1/projects/" + projectId + "/candidates")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"%s","linkedinUrl":"https://www.linkedin.com/in/%s/"}"""
                                .formatted(fullName, slug)))
                .andExpect(status().isCreated())
                .andReturn()).get("personId").asText();
    }

    private void firm(String name) throws Exception {
        String address = name.toLowerCase().replaceAll("[^a-z]", "") + "@" + domain;
        createWorkspace(verifiedUser("Alok Kumar", address), name);
        admin = login(address);
        adminId = db.queryForObject("select id::text from app_lm_user where email = ?", String.class, address);
        workspaceId = db.queryForObject(
                "select workspace_id::text from app_lm_workspace_member where user_id = ?::uuid", String.class, adminId);
    }

    private String mandate(String positionTitle) throws Exception {
        String clientId = body(mvc.perform(post("/api/v1/clients")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customName\":\"%s Unit\"}".formatted(positionTitle)))
                .andReturn()).get("id").asText();
        return body(mvc.perform(post("/api/v1/projects")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientId\":\"%s\",\"positionTitle\":\"%s\"}".formatted(clientId, positionTitle)))
                .andExpect(status().isCreated())
                .andReturn()).get("id").asText();
    }
}
