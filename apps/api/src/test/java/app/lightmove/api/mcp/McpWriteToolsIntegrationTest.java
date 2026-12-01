package app.lightmove.api.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.lightmove.api.FixtureJdbc;
import app.lightmove.api.IntegrationTest;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;

/**
 * The write tools: listed with honest hints, answered by the same gate as the public API's writes — the key's write
 * scope, the workspace's switch for AI apps (apart from its switch for keys), the caller's seat — and never offered to
 * an OAuth connection, whose consent cannot grant a write yet.
 */
@IntegrationTest
class McpWriteToolsIntegrationTest extends McpFlowSupport {

    @Autowired @FixtureJdbc JdbcTemplate db;

    @Test
    @DisplayName("the write tools are listed as writes, and a removal is not offered")
    void listedAsWrites() throws Exception {
        String key = keyOf(adminOf(domain), "candidates:write", "mcp:use");
        JsonNode tools = rpc(key, LIST_TOOLS).at("/result/tools");
        for (String name : new String[] {"uncava_change_candidate_status", "uncava_move_candidate_stage",
                "uncava_move_company_stage"}) {
            JsonNode tool = tools.valueStream().filter(listed -> listed.get("name").asText().equals(name)).findFirst()
                    .orElseThrow(() -> new AssertionError(name + " is not listed"));
            assertThat(tool.at("/annotations/readOnlyHint").asBoolean()).as(name).isFalse();
            assertThat(tool.at("/annotations/destructiveHint").asBoolean()).as(name).isTrue();
            assertThat(tool.at("/annotations/idempotentHint").asBoolean()).as(name).isTrue();
            assertThat(tool.at("/annotations/openWorldHint").asBoolean()).as(name).isFalse();
        }
        assertThat(tools.valueStream().map(tool -> tool.get("name").asText()))
                .noneMatch(name -> name.contains("remove") || name.contains("delete"));
    }

    @Test
    @DisplayName("a key's write waits for the workspace's switch for AI apps, then lands as the screens' write")
    void writesFollowTheAiAppSwitch() throws Exception {
        String admin = adminOf(domain);
        String projectId = project(admin, "Chief Financial Officer");
        String companyId = capture(admin, projectId, "ACWA Power");
        String candidateId = mapped(admin, projectId, companyId, "Layla Haddad");
        String key = keyOf(admin, "candidates:write", "companies:write", "mcp:use");
        String arguments = """
                {"positionId":"%s","candidateId":"%s","status":"contacted"}""".formatted(projectId, candidateId);

        allowWrites(admin, true, false);
        assertThat(refusalOf(tool(key, "uncava_change_candidate_status", arguments)))
                .as("the switch for keys does not open AI apps")
                .isEqualTo("This workspace does not allow changes through this connection. An admin of the "
                        + "workspace can allow them");

        allowWrites(admin, false, true);
        JsonNode changed = resultOf(tool(key, "uncava_change_candidate_status", arguments));
        assertThat(changed.get("status").asText()).isEqualTo("contacted");
        assertThat(resultOf(tool(key, "uncava_move_company_stage", """
                {"positionId":"%s","companyId":"%s","stage":"shortlisted"}""".formatted(projectId, companyId)))
                .get("stage").asText()).isEqualTo("shortlisted");
        JsonNode onScreen = spaCandidate(admin, projectId, candidateId);
        assertThat(onScreen.get("status").asText()).isEqualTo("contacted");
        assertThat(onScreen.get("triageStatus").asText()).isEqualTo("shortlisted");

        assertThat(db.queryForObject("""
                select count(*) from app_lm_audit_event
                where event_type = 'CAPABILITY_CALL' and metadata->>'via' = 'MCP_API_KEY'
                  and metadata->>'capability' = 'candidates.change_status' and outcome = 'SUCCESS'
                  and target_id = ?""", Integer.class, projectId)).isEqualTo(1);
    }

    @Test
    @DisplayName("a workspace key's write over MCP is its service account's, on any position of its workspace")
    void workspaceKeyWritesAsItsServiceAccount() throws Exception {
        String admin = adminOf(domain);
        String projectId = project(admin, "Chief Financial Officer");
        String candidateId = mapped(admin, projectId, capture(admin, projectId, "ACWA Power"), "Layla Haddad");
        allowWrites(admin, false, true);
        String key = serviceKeyOf(admin, "candidates:write", "mcp:use");

        assertThat(resultOf(tool(key, "uncava_move_candidate_stage", """
                {"positionId":"%s","candidateId":"%s","stage":"declined"}""".formatted(projectId, candidateId)))
                .get("fullName").asText()).isEqualTo("Layla Haddad");
        assertThat(spaCandidate(admin, projectId, candidateId).get("triageStatus").asText()).isEqualTo("declined");
        assertThat(db.queryForObject("""
                select u.full_name from app_lm_audit_event a join app_lm_user u on u.id = a.actor_user_id
                where a.event_type = 'CAPABILITY_CALL' and a.target_id = ? and a.outcome = 'SUCCESS'""",
                String.class, projectId)).isEqualTo("MCP test (workspace key)");
    }

    @Test
    @DisplayName("an add with an idempotency_key adds once, however often the model retries it")
    void addRunsOncePerIdempotencyKey() throws Exception {
        String admin = adminOf(domain);
        String projectId = project(admin, "Chief Financial Officer");
        allowWrites(admin, false, true);
        String key = keyOf(admin, "candidates:write", "mcp:use");
        String arguments = """
                {"positionId":"%s","fullName":"Layla Haddad","idempotency_key":"%s"}"""
                .formatted(projectId, UUID.randomUUID());

        String first = resultOf(tool(key, "uncava_add_candidate", arguments)).get("id").asText();
        assertThat(resultOf(tool(key, "uncava_add_candidate", arguments)).get("id").asText()).isEqualTo(first);
        assertThat(db.queryForObject("select count(*) from app_lm_project_candidate where project_id = ?::uuid",
                Integer.class, projectId)).isEqualTo(1);
        assertThat(refusalOf(tool(key, "uncava_add_candidate", """
                {"positionId":"%s","fullName":"Layla Haddad"}""".formatted(projectId))))
                .as("no key, and already on the position").isNotBlank();
    }

    @Test
    @DisplayName("a refusal is one plain sentence: no write scope, an unknown executive, a bad stage, no seat")
    void refusals() throws Exception {
        String admin = adminOf(domain);
        String finance = project(admin, "Chief Financial Officer");
        String candidateId = mapped(admin, finance, capture(admin, finance, "ACWA Power"), "Layla Haddad");
        allowWrites(admin, false, true);
        String reader = keyOf(admin, "candidates:read", "mcp:use");
        assertThat(refusalOf(tool(reader, "uncava_move_candidate_stage", """
                {"positionId":"%s","candidateId":"%s","stage":"declined"}""".formatted(finance, candidateId))))
                .startsWith("This connection lacks candidates:write.");

        String writer = keyOf(admin, "candidates:write", "mcp:use");
        UUID nobody = UUID.randomUUID();
        assertThat(refusalOf(tool(writer, "uncava_move_candidate_stage", """
                {"positionId":"%s","candidateId":"%s","stage":"declined"}""".formatted(finance, nobody))))
                .isEqualTo("No executive " + nobody + " is on this position. Find them with uncava_search_candidates "
                        + "or uncava_list_candidates.");
        assertThat(refusalOf(tool(writer, "uncava_move_candidate_stage", """
                {"positionId":"%s","candidateId":"%s","stage":"hired"}""".formatted(finance, candidateId))))
                .isEqualTo("The stage is inUniverse, shortlisted or declined");

        String sara = seatedResearcher(admin, project(admin, "Head of Retail"));
        String saraKey = keyOf(sara, "candidates:write", "mcp:use");
        assertThat(refusalOf(tool(saraKey, "uncava_move_candidate_stage", """
                {"positionId":"%s","candidateId":"%s","stage":"declined"}""".formatted(finance, candidateId))))
                .startsWith("No position " + finance + " is readable");
        assertThat(spaCandidate(admin, finance, candidateId).get("triageStatus").asText()).isEqualTo("inUniverse");
    }

    @Test
    @DisplayName("an OAuth connection is told it cannot write rather than sent to ask for a scope no consent grants")
    void oauthIsNotSteppedUpToAWrite() throws Exception {
        String admin = adminOf(domain);
        String finance = project(admin, "Chief Financial Officer");
        String candidateId = mapped(admin, finance, capture(admin, finance, "ACWA Power"), "Layla Haddad");
        allowWrites(admin, false, true);
        String token = connect(registerClient(), admin, "candidates:read").get("access_token").asText();

        assertThat(refusalOf(tool(token, "uncava_move_candidate_stage", """
                {"positionId":"%s","candidateId":"%s","stage":"declined"}""".formatted(finance, candidateId))))
                .startsWith("This connection lacks candidates:write.");
        assertThat(spaCandidate(admin, finance, candidateId).get("triageStatus").asText()).isEqualTo("inUniverse");
    }

    private void allowWrites(String admin, boolean publicApi, boolean mcp) throws Exception {
        mvc.perform(put("/api/v1/workspace/external-writes").header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"publicApi\":%s,\"mcp\":%s}".formatted(publicApi, mcp)))
                .andExpect(status().isOk());
    }

    private String mapped(String admin, String projectId, String companyId, String fullName) throws Exception {
        return body(mvc.perform(post("/api/v1/projects/" + projectId + "/candidates")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"triageCompanyId":"%s","fullName":"%s"}""".formatted(companyId, fullName)))
                .andExpect(status().isCreated()).andReturn()).get("id").asText();
    }

    private JsonNode spaCandidate(String bearer, String projectId, String candidateId) throws Exception {
        return body(mvc.perform(get("/api/v1/projects/" + projectId + "/candidates/" + candidateId)
                        .header("Authorization", "Bearer " + bearer))
                .andExpect(status().isOk()).andReturn());
    }
}
