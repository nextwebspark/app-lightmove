package app.lightmove.api.publicapi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.lightmove.api.FixtureJdbc;
import app.lightmove.api.FlowTestSupport;
import app.lightmove.api.IntegrationTest;
import app.lightmove.api.publicapi.service.PublicIdempotency;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;

/**
 * Changing data with a key: the write scope, the workspace's own switch, the owner's live seat, and the version a
 * removal must name. Every change is checked from the SPA's side as well, so a write here is the write the screens
 * make. The test profile allows each key five requests a minute, so each test spends its keys with that in mind.
 */
@IntegrationTest
class PublicApiWriteIntegrationTest extends FlowTestSupport {

    private static final String PROJECTS = "/api/v1/public/projects";

    @Autowired @FixtureJdbc JdbcTemplate db;
    @Autowired PublicIdempotency idempotency;

    @Test
    @DisplayName("a write waits for the admin's switch, then lands as the screens' own write, audited with its key")
    void writesFollowTheWorkspaceSwitch() throws Exception {
        String admin = adminOf(domain);
        String projectId = project(admin, "Chief Financial Officer");
        String candidateId = map(admin, projectId, capture(admin, projectId, "ACWA Power"), "Layla Haddad");
        JsonNode key = createKey(admin, """
                {"name":"ATS sync","scopes":["candidates:write"]}""");
        assertThat(key.at("/key/scopes").valueStream().map(JsonNode::asText).toList())
                .as("a write brings its read").containsExactly("candidates:read", "candidates:write");
        String secret = key.get("secret").asText();
        String keyId = key.at("/key/id").asText();
        String statusUrl = PROJECTS + "/" + projectId + "/candidates/" + candidateId + "/status";

        assertThat(send(put(statusUrl), secret, "{\"status\":\"contacted\"}", 403).get("code").asText())
                .isEqualTo("EXTERNAL_WRITES_DISABLED");
        allowWrites(admin, true, false);

        MvcResult changed = mvc.perform(withKey(put(statusUrl), secret).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"contacted\"}"))
                .andExpect(status().isOk()).andReturn();
        assertThat(body(changed).get("status").asText()).isEqualTo("contacted");
        assertThat(changed.getResponse().getHeader(HttpHeaders.ETAG)).matches("\"\\d+\"");
        assertThat(spaCandidate(admin, projectId, candidateId).get("status").asText()).isEqualTo("contacted");

        List<Map<String, Object>> calls = db.queryForList("""
                select outcome, target_id, actor_user_id, metadata->>'via' as via, metadata->>'reason' as reason
                from app_lm_audit_event
                where event_type = 'CAPABILITY_CALL' and metadata->>'credentialId' = ?
                  and metadata->>'capability' = 'candidates.change_status'
                order by id""", keyId);
        assertThat(calls).extracting(call -> call.get("outcome")).containsExactly("FAILURE", "SUCCESS");
        assertThat(calls.getFirst().get("reason")).isEqualTo("EXTERNAL_WRITES_DISABLED");
        assertThat(calls.getLast().get("target_id")).isEqualTo(projectId);
        assertThat(calls.getLast().get("actor_user_id")).isNotNull();
        assertThat(calls.getLast().get("via")).isEqualTo("API_KEY_PERSONAL");
    }

    @Test
    @DisplayName("only an admin turns writes on, one door at a time")
    void onlyAnAdminTurnsWritesOn() throws Exception {
        String admin = adminOf(domain);
        String sara = seatedResearcher(admin, project(admin, "Head of Retail"));
        mvc.perform(put("/api/v1/workspace/external-writes").header("Authorization", "Bearer " + sara)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"publicApi\":true,\"mcp\":true}"))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/v1/workspace/external-writes").header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"publicApi\":true}"))
                .andExpect(status().isBadRequest());

        JsonNode allowed = allowWrites(admin, false, true);
        assertThat(allowed.get("publicApi").asBoolean()).isFalse();
        assertThat(allowed.get("mcp").asBoolean()).isTrue();
        assertThat(body(mvc.perform(get("/api/v1/workspace/external-writes").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk()).andReturn()).get("mcp").asBoolean()).isTrue();
    }

    @Test
    @DisplayName("a personal key writes only where its owner works the position, and never another workspace's")
    void writesFollowTheSeat() throws Exception {
        String admin = adminOf(domain);
        String finance = project(admin, "Chief Financial Officer");
        String candidateId = map(admin, finance, capture(admin, finance, "ACWA Power"), "Layla Haddad");
        String sara = seatedResearcher(admin, project(admin, "Head of Retail"));
        allowWrites(admin, true, false);
        String statusUrl = PROJECTS + "/" + finance + "/candidates/" + candidateId + "/status";

        String saraKey = secret(sara, """
                {"name":"Sara's sync","scopes":["candidates:write"]}""");
        assertThat(send(put(statusUrl), saraKey, "{\"status\":\"contacted\"}", 403).get("code").asText())
                .isEqualTo("FORBIDDEN");

        String outsiderAdmin = adminOf("other-" + domain);
        allowWrites(outsiderAdmin, true, false);
        String outsider = secret(outsiderAdmin, """
                {"name":"Elsewhere","scopes":["candidates:write"]}""");
        assertThat(send(put(statusUrl), outsider, "{\"status\":\"contacted\"}", 404).get("code").asText())
                .isEqualTo("NOT_FOUND");
        assertThat(spaCandidate(admin, finance, candidateId).get("status").asText()).isEqualTo("identified");
    }

    @Test
    @DisplayName("each write asks its own scope")
    void scopes() throws Exception {
        String admin = adminOf(domain);
        String projectId = project(admin, "Chief Financial Officer");
        String companyId = capture(admin, projectId, "ACWA Power");
        String candidateId = map(admin, projectId, companyId, "Layla Haddad");
        allowWrites(admin, true, false);

        String reader = secret(admin, """
                {"name":"Reader","scopes":["candidates:read"]}""");
        JsonNode refused = send(put(PROJECTS + "/" + projectId + "/candidates/" + candidateId + "/status"), reader,
                "{\"status\":\"contacted\"}", 403);
        assertThat(refused.get("code").asText()).isEqualTo("API_KEY_SCOPE_MISSING");
        assertThat(refused.get("requiredScope").asText()).isEqualTo("candidates:write");

        String companies = secret(admin, """
                {"name":"Companies","scopes":["companies:write"]}""");
        assertThat(send(put(PROJECTS + "/" + projectId + "/candidates/" + candidateId + "/stage"), companies,
                "{\"stage\":\"shortlisted\"}", 403).get("requiredScope").asText()).isEqualTo("candidates:write");
        assertThat(send(put(PROJECTS + "/" + projectId + "/companies/" + companyId + "/stage"), companies,
                "{\"stage\":\"shortlisted\"}", 200).get("stage").asText()).isEqualTo("shortlisted");
        assertThat(spaCandidate(admin, projectId, candidateId).get("triageStatus").asText())
                .as("the company carried its executive with it").isEqualTo("shortlisted");
    }

    @Test
    @DisplayName("a workspace key writes as its own service account: named on the change, in no roster, signing in nowhere")
    void workspaceKeyWritesAsItsServiceAccount() throws Exception {
        String admin = adminOf(domain);
        String projectId = project(admin, "Chief Financial Officer");
        String candidateId = map(admin, projectId, capture(admin, projectId, "ACWA Power"), "Layla Haddad");
        allowWrites(admin, true, false);
        JsonNode key = createKey(admin, """
                {"name":"ATS sync","kind":"SERVICE","scopes":["candidates:write"]}""");
        String secret = key.get("secret").asText();

        assertThat(send(put(PROJECTS + "/" + projectId + "/candidates/" + candidateId + "/status"), secret,
                "{\"status\":\"contacted\"}", 200).get("status").asText()).isEqualTo("contacted");

        Map<String, Object> account = db.queryForMap("""
                select u.id, u.kind, u.full_name, u.email, u.password_hash
                from app_lm_api_key k join app_lm_user u on u.id = k.service_user_id
                where k.id = ?::uuid""", key.at("/key/id").asText());
        assertThat(account.get("kind")).isEqualTo("SERVICE");
        assertThat(account.get("full_name")).isEqualTo("ATS sync (workspace key)");
        assertThat((String) account.get("email")).endsWith("@service.uncava.invalid");
        assertThat(account.get("password_hash")).isNull();
        String serviceUserId = account.get("id").toString();
        assertThat(db.queryForObject("""
                select count(*) from app_lm_person_activity where project_id = ?::uuid and actor_user_id = ?::uuid""",
                Integer.class, projectId, serviceUserId)).as("the executive's history names the key's account")
                .isPositive();
        assertThat(db.queryForObject("""
                select metadata->>'via' from app_lm_audit_event
                where event_type = 'CAPABILITY_CALL' and actor_user_id = ?::uuid""", String.class, serviceUserId))
                .isEqualTo("API_KEY_SERVICE");
        assertThat(db.queryForObject("select count(*) from app_lm_workspace_member where user_id = ?::uuid",
                Integer.class, serviceUserId)).as("no membership, so no roster, seat or picker").isZero();

        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"anything\"}".formatted(account.get("email"))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Uncava-On-Behalf-Of narrows a workspace key to a member's own reach, and is refused from a personal key")
    void onBehalfOfOnlyNarrows() throws Exception {
        String admin = adminOf(domain);
        String finance = project(admin, "Chief Financial Officer");
        String retail = project(admin, "Head of Retail");
        String financeCandidate = map(admin, finance, capture(admin, finance, "ACWA Power"), "Layla Haddad");
        String retailCandidate = map(admin, retail, capture(admin, retail, "Majid Al Futtaim"), "Omar Saleh");
        String sara = seatedResearcher(admin, retail);
        String saraId = workspaceMemberUserId(admin, "sara@" + domain);
        allowWrites(admin, true, false);
        String service = secret(admin, """
                {"name":"ATS sync","kind":"SERVICE","scopes":["candidates:write"]}""");

        assertThat(send(put(PROJECTS + "/" + finance + "/candidates/" + financeCandidate + "/status")
                        .header("Uncava-On-Behalf-Of", saraId), service, "{\"status\":\"contacted\"}", 403)
                .get("code").asText()).as("Sara has no seat on Finance").isEqualTo("FORBIDDEN");
        send(put(PROJECTS + "/" + retail + "/candidates/" + retailCandidate + "/status")
                .header("Uncava-On-Behalf-Of", saraId), service, "{\"status\":\"contacted\"}", 200);
        assertThat(db.queryForObject("""
                select count(*) from app_lm_person_activity where project_id = ?::uuid and actor_user_id = ?::uuid""",
                Integer.class, retail, saraId)).as("the change is Sara's").isPositive();
        assertThat(db.queryForObject("""
                select metadata->>'onBehalfOf' from app_lm_audit_event
                where event_type = 'CAPABILITY_CALL' and target_id = ? and outcome = 'SUCCESS'""",
                String.class, retail)).isEqualTo(saraId);
        assertThat(send(put(PROJECTS + "/" + retail + "/candidates/" + retailCandidate + "/status")
                        .header("Uncava-On-Behalf-Of", UUID.randomUUID().toString()), service,
                "{\"status\":\"engaged\"}", 400).get("code").asText()).isEqualTo("API_KEY_ON_BEHALF_OF_INVALID");

        String saraKey = secret(sara, """
                {"name":"Sara's sync","scopes":["candidates:write"]}""");
        assertThat(send(put(PROJECTS + "/" + retail + "/candidates/" + retailCandidate + "/status")
                        .header("Uncava-On-Behalf-Of", saraId), saraKey, "{\"status\":\"engaged\"}", 400)
                .get("code").asText()).as("a personal key acts for its owner alone")
                .isEqualTo("API_KEY_ON_BEHALF_OF_INVALID");
    }

    @Test
    @DisplayName("an add with an Idempotency-Key runs once: a retry answers the first result, another body is refused")
    void addRunsOncePerIdempotencyKey() throws Exception {
        String admin = adminOf(domain);
        String projectId = project(admin, "Chief Financial Officer");
        String companyId = capture(admin, projectId, "ACWA Power");
        allowWrites(admin, true, false);
        String secret = secret(admin, """
                {"name":"ATS","scopes":["candidates:write"]}""");
        String url = PROJECTS + "/" + projectId + "/candidates";
        String layla = "{\"fullName\":\"Layla Haddad\",\"title\":\"CFO\",\"companyId\":\"" + companyId + "\"}";

        MvcResult first = mvc.perform(withKey(post(url), secret).header("Idempotency-Key", "ats-1")
                        .contentType(MediaType.APPLICATION_JSON).content(layla))
                .andExpect(status().isCreated()).andReturn();
        String candidateId = body(first).get("id").asText();
        assertThat(body(first).get("companyId").asText()).isEqualTo(companyId);
        assertThat(body(first).get("status").asText()).as("the pipeline's first").isEqualTo("identified");
        assertThat(first.getResponse().getHeader(HttpHeaders.LOCATION)).endsWith(url + "/" + candidateId);
        assertThat(first.getResponse().getHeader(HttpHeaders.ETAG)).matches("\"\\d+\"");
        assertThat(first.getResponse().getHeader("Idempotent-Replayed")).isEqualTo("false");

        MvcResult retried = mvc.perform(withKey(post(url), secret).header("Idempotency-Key", "ats-1")
                        .contentType(MediaType.APPLICATION_JSON).content(layla))
                .andExpect(status().isCreated()).andReturn();
        assertThat(body(retried).get("id").asText()).isEqualTo(candidateId);
        assertThat(retried.getResponse().getHeader("Idempotent-Replayed")).isEqualTo("true");

        assertThat(send(post(url).header("Idempotency-Key", "ats-1"), secret,
                "{\"fullName\":\"Omar Saleh\"}", 422).get("code").asText()).isEqualTo("IDEMPOTENCY_KEY_REUSED");
        assertThat(send(post(url).header("Idempotency-Key", "has a space"), secret, layla, 400).get("code").asText())
                .isEqualTo("IDEMPOTENCY_KEY_INVALID");
        assertThat(db.queryForObject("select count(*) from app_lm_project_candidate where project_id = ?::uuid",
                Integer.class, projectId)).as("one add, whatever the retries").isEqualTo(1);

        db.update("update app_lm_idempotency_record set expires_at = now() - interval '1 minute' "
                + "where idempotency_key = 'ats-1'");
        idempotency.purgeExpired();
        assertThat(db.queryForObject("select count(*) from app_lm_idempotency_record where idempotency_key = 'ats-1'",
                Integer.class)).as("the hourly sweep reaches every workspace's expired keys").isZero();
    }

    @Test
    @DisplayName("a failed add gives its key back, and the add answers the Add form's own refusals")
    void addKeepsTheScreensRules() throws Exception {
        String admin = adminOf(domain);
        String projectId = project(admin, "Chief Financial Officer");
        String otherCompany = capture(admin, project(admin, "Head of Retail"), "Majid Al Futtaim");
        allowWrites(admin, true, false);
        String secret = secret(admin, """
                {"name":"ATS","scopes":["candidates:write"]}""");
        String url = PROJECTS + "/" + projectId + "/candidates";

        assertThat(send(post(url).header("Idempotency-Key", "ats-2"), secret,
                "{\"fullName\":\"Layla Haddad\",\"companyId\":\"" + otherCompany + "\"}", 404).get("code").asText())
                .as("another position's company").isEqualTo("NOT_FOUND");
        send(post(url).header("Idempotency-Key", "ats-2"), secret, "{\"fullName\":\"Layla Haddad\"}", 201);
        assertThat(send(post(url), secret, "{\"fullName\":\"Layla Haddad\"}", 409).get("code").asText())
                .as("already on the position").isEqualTo("CANDIDATE_ALREADY_MAPPED");
        send(post(url), secret, "{\"fullName\":\"Omar Saleh\",\"notes\":\"call him\"}", 400);
    }

    private String workspaceMemberUserId(String admin, String email) throws Exception {
        return db.queryForObject("select id::text from app_lm_user where email = ?", String.class, email);
    }

    @Test
    @DisplayName("a body is held to its fields: a bad value or a field the route does not take is refused")
    void bodiesAreAllowlists() throws Exception {
        String admin = adminOf(domain);
        String projectId = project(admin, "Chief Financial Officer");
        String candidateId = map(admin, projectId, capture(admin, projectId, "ACWA Power"), "Layla Haddad");
        allowWrites(admin, true, false);
        String secret = secret(admin, """
                {"name":"ATS","scopes":["candidates:write"]}""");
        String stageUrl = PROJECTS + "/" + projectId + "/candidates/" + candidateId + "/stage";

        JsonNode badStage = send(put(stageUrl), secret, "{\"stage\":\"hired\"}", 400);
        assertThat(badStage.get("code").asText()).isEqualTo("VALIDATION_FAILED");
        assertThat(badStage.at("/fieldErrors/stage").asText())
                .isEqualTo("The stage is inUniverse, shortlisted or declined");
        send(put(stageUrl), secret, "{\"stage\":\"declined\",\"workspaceId\":\"" + UUID.randomUUID() + "\"}", 400);

        send(put(stageUrl), secret, "{\"stage\":\"declined\"}", 200);
        assertThat(spaCandidate(admin, projectId, candidateId).get("triageStatus").asText()).isEqualTo("declined");
    }

    @Test
    @DisplayName("a removal names the version it read: none is 428, a stale or weak one 412, the current one removes")
    void removalNamesTheVersionItSaw() throws Exception {
        String admin = adminOf(domain);
        String projectId = project(admin, "Chief Financial Officer");
        String candidateId = map(admin, projectId, capture(admin, projectId, "ACWA Power"), "Layla Haddad");
        allowWrites(admin, true, false);
        String url = PROJECTS + "/" + projectId + "/candidates/" + candidateId;
        String first = secret(admin, """
                {"name":"ATS","scopes":["candidates:write"]}""");

        assertThat(send(delete(url), first, null, 428).get("code").asText()).isEqualTo("PRECONDITION_REQUIRED");
        String read = mvc.perform(withKey(get(url), first)).andExpect(status().isOk()).andReturn()
                .getResponse().getHeader(HttpHeaders.ETAG);
        String changed = mvc.perform(withKey(put(url + "/status"), first).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"contacted\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getHeader(HttpHeaders.ETAG);
        assertThat(changed).isNotEqualTo(read);
        assertThat(send(delete(url).header(HttpHeaders.IF_MATCH, read), first, null, 412).get("code").asText())
                .isEqualTo("PRECONDITION_FAILED");

        String second = secret(admin, """
                {"name":"ATS again","scopes":["candidates:write"]}""");
        send(delete(url).header(HttpHeaders.IF_MATCH, "W/" + changed), second, null, 412);
        mvc.perform(withKey(delete(url).header(HttpHeaders.IF_MATCH, changed), second))
                .andExpect(status().isNoContent());
        mvc.perform(withKey(get(url), second)).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/projects/" + projectId + "/candidates/" + candidateId)
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isNotFound());
    }

    private JsonNode allowWrites(String admin, boolean publicApi, boolean mcp) throws Exception {
        return body(mvc.perform(put("/api/v1/workspace/external-writes").header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"publicApi\":%s,\"mcp\":%s}".formatted(publicApi, mcp)))
                .andExpect(status().isOk()).andReturn());
    }

    private JsonNode send(MockHttpServletRequestBuilder request, String secret, String json, int expectedStatus)
            throws Exception {
        MockHttpServletRequestBuilder keyed = withKey(request, secret);
        if (json != null) {
            keyed.contentType(MediaType.APPLICATION_JSON).content(json);
        }
        MvcResult answered = mvc.perform(keyed).andReturn();
        assertThat(answered.getResponse().getStatus()).as(answered.getResponse().getContentAsString())
                .isEqualTo(expectedStatus);
        return body(answered);
    }

    private static MockHttpServletRequestBuilder withKey(MockHttpServletRequestBuilder request, String secret) {
        return request.header("Authorization", "Bearer " + secret);
    }

    private JsonNode spaCandidate(String bearer, String projectId, String candidateId) throws Exception {
        return body(mvc.perform(get("/api/v1/projects/" + projectId + "/candidates/" + candidateId)
                        .header("Authorization", "Bearer " + bearer))
                .andExpect(status().isOk()).andReturn());
    }

    private String adminOf(String emailDomain) throws Exception {
        String alok = "alok@" + emailDomain;
        createWorkspace(verifiedUser("Alok Kumar", alok), "Writes Firm");
        return login(alok);
    }

    private String seatedResearcher(String admin, String projectId) throws Exception {
        String sara = "sara@" + domain;
        inviteAndAccept(admin, "Sara Al-Mansour", sara, "MEMBER");
        mvc.perform(put("/api/v1/projects/" + projectId + "/members/" + memberIdOf(admin, sara))
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"role":"RESEARCHER"}"""))
                .andExpect(status().isOk());
        return login(sara);
    }

    private String project(String admin, String title) throws Exception {
        String clientId = body(mvc.perform(post("/api/v1/clients")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"customName":"Client %s"}""".formatted(UUID.randomUUID())))
                .andExpect(status().isCreated())
                .andReturn()).get("id").asText();
        return body(mvc.perform(post("/api/v1/projects")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"clientId":"%s","positionTitle":"%s"}""".formatted(clientId, title)))
                .andExpect(status().isCreated())
                .andReturn()).get("id").asText();
    }

    private String capture(String admin, String projectId, String companyName) throws Exception {
        return body(mvc.perform(post("/api/v1/projects/" + projectId + "/triage/capture")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"companyName":"%s"}""".formatted(companyName)))
                .andExpect(status().isCreated())
                .andReturn()).get("id").asText();
    }

    private String map(String admin, String projectId, String companyId, String fullName) throws Exception {
        return body(mvc.perform(post("/api/v1/projects/" + projectId + "/candidates")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"triageCompanyId":"%s","fullName":"%s"}""".formatted(companyId, fullName)))
                .andExpect(status().isCreated())
                .andReturn()).get("id").asText();
    }

    private String secret(String bearer, String requestBody) throws Exception {
        return createKey(bearer, requestBody).get("secret").asText();
    }

    private JsonNode createKey(String bearer, String requestBody) throws Exception {
        return body(mvc.perform(post("/api/v1/workspace/api-keys").header("Authorization", "Bearer " + bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(requestBody))
                .andExpect(status().isCreated()).andReturn());
    }
}
