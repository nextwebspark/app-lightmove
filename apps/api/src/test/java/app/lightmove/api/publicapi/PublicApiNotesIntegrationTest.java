package app.lightmove.api.publicapi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.lightmove.api.FixtureJdbc;
import app.lightmove.api.IntegrationTest;
import app.lightmove.api.mcp.McpFlowSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;

/**
 * Notes over the public API and MCP: read under notes:read beside the record's own read scope, added once per
 * Idempotency-Key through the drawers' services, and always a person's words, so a workspace key names one.
 */
@IntegrationTest
class PublicApiNotesIntegrationTest extends McpFlowSupport {

    @Autowired @FixtureJdbc JdbcTemplate db;

    @Test
    @DisplayName("a note is added once per key, listed with its author, and an executive's may be about every position")
    void addsAndLists() throws Exception {
        Firm firm = firm();
        String key = keyOf(firm.admin, "notes:write", "companies:read", "candidates:read");
        String companyNotes = "/api/v1/public/projects/" + firm.projectId + "/companies/" + firm.companyId + "/notes";
        String body = "{\"body\":\"Board approved the CFO search.\",\"kind\":\"call\"}";

        JsonNode added = expect(post(companyNotes).header("Idempotency-Key", "note-1"), key, body, 201);
        assertThat(added.get("kind").asText()).isEqualTo("call");
        assertThat(added.get("authorName").asText()).isEqualTo("Alok Kumar");
        assertThat(added.get("forAllPositions").isNull()).isTrue();
        assertThat(expect(post(companyNotes).header("Idempotency-Key", "note-1"), key, body, 201).get("id").asText())
                .as("the retry adds nothing twice").isEqualTo(added.get("id").asText());
        assertThat(expect(get(companyNotes), key, null, 200).get("notes")).hasSize(1);

        String executiveNotes = "/api/v1/public/projects/" + firm.projectId + "/candidates/" + firm.candidateId
                + "/notes";
        expect(post(executiveNotes), key, "{\"body\":\"Prefers Riyadh.\",\"forAllPositions\":true}", 201);
        JsonNode listed = expect(get(executiveNotes), key, null, 200).get("notes");
        assertThat(listed).hasSize(1);
        assertThat(listed.get(0).get("body").asText()).isEqualTo("Prefers Riyadh.");
        assertThat(listed.get(0).get("forAllPositions").asBoolean()).isTrue();
        assertThat(db.queryForObject("""
                select count(*) from app_lm_person_note n join app_lm_project_candidate c on c.person_id = n.person_id
                where c.id = ?::uuid and n.project_id is null""", Integer.class, firm.candidateId))
                .as("a note about them on every position").isEqualTo(1);
    }

    @Test
    @DisplayName("each scope is asked for, another position's company is not found, and a body keeps the form's rules")
    void keepsTheRules() throws Exception {
        Firm firm = firm();
        String companyNotes = "/api/v1/public/projects/" + firm.projectId + "/companies/" + firm.companyId + "/notes";

        assertThat(expect(get(companyNotes), keyOf(firm.admin, "companies:read"), null, 403).get("requiredScope")
                .asText()).isEqualTo("notes:read");
        assertThat(expect(get(companyNotes), keyOf(firm.admin, "notes:read"), null, 403).get("requiredScope")
                .asText()).isEqualTo("companies:read");
        String reader = keyOf(firm.admin, "notes:read", "companies:read");
        assertThat(expect(post(companyNotes), reader, "{\"body\":\"x\"}", 403).get("requiredScope").asText())
                .isEqualTo("notes:write");

        String key = keyOf(firm.admin, "notes:write", "companies:read");
        String elsewhere = project(firm.admin, "Head of Retail");
        assertThat(expect(get("/api/v1/public/projects/" + elsewhere + "/companies/" + firm.companyId + "/notes"),
                key, null, 404).get("code").asText()).isEqualTo("NOT_FOUND");
        assertThat(expect(post(companyNotes), key, "{\"body\":\"  \"}", 400).get("code").asText())
                .isEqualTo("VALIDATION_FAILED");
        assertThat(expect(post(companyNotes), key, "{\"body\":\"x\",\"kind\":\"email\"}", 400).get("code").asText())
                .as("a logged email is the mailbox's to file").isEqualTo("VALIDATION_FAILED");
        assertThat(expect(post(companyNotes), key, "{\"body\":\"x\",\"forAllPositions\":true}", 400).get("code")
                .asText()).isEqualTo("VALIDATION_FAILED");
        assertThat(expect(post(companyNotes), key, "{\"body\":\"x\",\"pinned\":true}", 400).get("code").asText())
                .as("a field the route does not take").isEqualTo("VALIDATION_FAILED");
    }

    @Test
    @DisplayName("a workspace key reads notes, and adds one only as a member it names")
    void workspaceKeyWritesAsAMember() throws Exception {
        Firm firm = firm();
        String key = serviceKeyOf(firm.admin, "notes:write", "candidates:read");
        String notes = "/api/v1/public/projects/" + firm.projectId + "/candidates/" + firm.candidateId + "/notes";

        assertThat(expect(post(notes), key, "{\"body\":\"Synced from the ATS.\"}", 400).get("code").asText())
                .isEqualTo("API_KEY_ON_BEHALF_OF_REQUIRED");
        assertThat(expect(post(notes).header("Uncava-On-Behalf-Of", firm.adminUserId), key,
                "{\"body\":\"Synced from the ATS.\"}", 201).get("authorName").asText()).isEqualTo("Alok Kumar");
        assertThat(expect(get(notes), key, null, 200).get("notes")).hasSize(1);
    }

    @Test
    @DisplayName("an AI app adds and lists notes through the same capabilities")
    void overMcp() throws Exception {
        Firm firm = firm();
        allowWrites(firm.admin, false, true);
        String key = keyOf(firm.admin, "notes:write", "candidates:read", "mcp:use");

        resultOf(tool(key, "uncava_add_executive_note", """
                {"positionId":"%s","candidateId":"%s","body":"Asked for the board pack.","idempotency_key":"mcp-n1"}"""
                .formatted(firm.projectId, firm.candidateId)));
        JsonNode listed = resultOf(tool(key, "uncava_list_executive_notes", """
                {"positionId":"%s","candidateId":"%s"}""".formatted(firm.projectId, firm.candidateId)));
        assertThat(listed.get("notes")).hasSize(1);
        assertThat(listed.at("/notes/0/body").asText()).isEqualTo("Asked for the board pack.");
    }

    private record Firm(String admin, String adminUserId, String projectId, String companyId, String candidateId) {}

    private Firm firm() throws Exception {
        String admin = adminOf(domain);
        String projectId = project(admin, "Chief Financial Officer");
        String companyId = capture(admin, projectId, "ACWA Power");
        String candidateId = body(mvc.perform(post("/api/v1/projects/" + projectId + "/candidates")
                        .header("Authorization", "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"triageCompanyId\":\"" + companyId + "\",\"fullName\":\"Layla Haddad\"}"))
                .andExpect(status().isCreated()).andReturn()).get("id").asText();
        allowWrites(admin, true, false);
        String adminUserId = db.queryForObject("select id::text from app_lm_user where email = ?", String.class,
                "alok@" + domain);
        return new Firm(admin, adminUserId, projectId, companyId, candidateId);
    }

    private JsonNode expect(MockHttpServletRequestBuilder request, String key, String json, int expected)
            throws Exception {
        request.header("Authorization", "Bearer " + key);
        if (json != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(json);
        }
        MvcResult answered = mvc.perform(request).andReturn();
        assertThat(answered.getResponse().getStatus()).as(answered.getResponse().getContentAsString())
                .isEqualTo(expected);
        return body(answered);
    }

    private void allowWrites(String admin, boolean publicApi, boolean mcp) throws Exception {
        mvc.perform(put("/api/v1/workspace/external-writes").header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"publicApi\":%s,\"mcp\":%s}".formatted(publicApi, mcp)))
                .andExpect(status().isOk());
    }
}
