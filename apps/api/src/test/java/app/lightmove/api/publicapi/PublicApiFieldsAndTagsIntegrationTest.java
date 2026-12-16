package app.lightmove.api.publicapi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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
 * A position's own columns and the talent pool's tags over the public API and MCP: values set by key and kept for
 * every key left out, never read back; tags given and taken as the Candidates page does, a workspace key acting for a
 * member it names.
 */
@IntegrationTest
class PublicApiFieldsAndTagsIntegrationTest extends McpFlowSupport {

    @Autowired @FixtureJdbc JdbcTemplate db;

    @Test
    @DisplayName("a value is set by key, the others kept, a cleared one removed, and an unknown key refused")
    void setsColumnValues() throws Exception {
        Firm firm = firm();
        define(firm, "candidate", "Board seat", "boolean");
        define(firm, "candidate", "Notice period", "text");
        String key = keyOf(firm.admin, "candidates:write", "projects:read");

        JsonNode columns = expect(get("/api/v1/public/projects/" + firm.projectId + "/columns"), key, null, 200)
                .get("columns");
        assertThat(columns).hasSize(2);
        String board = columns.get(0).get("key").asText();
        String notice = columns.get(1).get("key").asText();

        String fields = "/api/v1/public/projects/" + firm.projectId + "/candidates/" + firm.candidateId + "/fields";
        JsonNode set = expect(put(fields), key, "{\"values\":{\"%s\":\"yes\",\"%s\":\"3 months\"}}"
                .formatted(board, notice), 200);
        assertThat(set.get("set")).hasSize(2);
        assertThat(customFields(firm.candidateId)).contains("\"" + board + "\": \"true\"").contains("3 months");

        assertThat(expect(put(fields), key, "{\"values\":{\"%s\":\"\"}}".formatted(notice), 200).get("cleared")
                .get(0).asText()).isEqualTo(notice);
        assertThat(customFields(firm.candidateId)).as("the board seat is kept").contains(board)
                .doesNotContain("3 months");

        assertThat(expect(put(fields), key, "{\"values\":{\"made_up\":\"x\"}}", 400).get("code").asText())
                .isEqualTo("VALIDATION_FAILED");
        assertThat(expect(put(fields), key, "{\"values\":{\"%s\":\"maybe\"}}".formatted(board), 400).get("code")
                .asText()).as("a boolean column takes yes or no").isEqualTo("VALIDATION_FAILED");
        assertThat(expect(get("/api/v1/public/projects/" + firm.projectId + "/candidates/" + firm.candidateId),
                keyOf(firm.admin, "candidates:read"), null, 200).has("customFields"))
                .as("values are never read back").isFalse();
    }

    @Test
    @DisplayName("a person is tagged and untagged once each, and a workspace key does it for a member it names")
    void tagsPeople() throws Exception {
        Firm firm = firm();
        String key = keyOf(firm.admin, "people:write");
        JsonNode tags = expect(get("/api/v1/public/people/tags"), key, null, 200).get("tags");
        assertThat(tags).isNotEmpty();
        String tagId = tags.get(0).get("id").asText();
        String tagged = "/api/v1/public/people/" + firm.personId + "/tags/" + tagId;

        assertThat(expect(put(tagged), key, null, 200).get("tagIds")).hasSize(1);
        assertThat(expect(put(tagged), key, null, 200).get("tagIds")).as("tagging twice leaves one").hasSize(1);
        assertThat(expect(delete(tagged), key, null, 200).get("tagIds")).isEmpty();

        String workspaceKey = serviceKeyOf(firm.admin, "people:write");
        assertThat(expect(put(tagged), workspaceKey, null, 400).get("code").asText())
                .isEqualTo("API_KEY_ON_BEHALF_OF_REQUIRED");
        assertThat(expect(put(tagged).header("Uncava-On-Behalf-Of", firm.adminUserId), workspaceKey, null, 200)
                .get("tagIds")).hasSize(1);
        assertThat(expect(put(tagged), keyOf(firm.admin, "people:read"), null, 403).get("requiredScope").asText())
                .isEqualTo("people:write");
    }

    @Test
    @DisplayName("an AI app reads the columns, sets a company's value and tags a person through the same capabilities")
    void overMcp() throws Exception {
        Firm firm = firm();
        allowWrites(firm.admin, false, true);
        define(firm, "company", "Region", "text");
        String key = keyOf(firm.admin, "projects:read", "companies:write", "people:write", "mcp:use");

        String region = resultOf(tool(key, "uncava_list_columns", """
                {"positionId":"%s"}""".formatted(firm.projectId))).at("/columns/0/key").asText();
        assertThat(resultOf(tool(key, "uncava_set_company_fields", """
                {"positionId":"%s","companyId":"%s","values":{"%s":"GCC"}}"""
                .formatted(firm.projectId, firm.companyId, region))).get("set")).hasSize(1);
        String tagId = resultOf(tool(key, "uncava_list_tags", "{}")).at("/tags/0/id").asText();
        assertThat(resultOf(tool(key, "uncava_tag_person", """
                {"personId":"%s","tagId":"%s"}""".formatted(firm.personId, tagId))).get("tagIds")).hasSize(1);
    }

    private record Firm(String admin, String adminUserId, String projectId, String companyId, String candidateId,
                        String personId) {}

    private Firm firm() throws Exception {
        String admin = adminOf(domain);
        String projectId = project(admin, "Chief Financial Officer");
        String companyId = capture(admin, projectId, "ACWA Power");
        JsonNode candidate = body(mvc.perform(post("/api/v1/projects/" + projectId + "/candidates")
                        .header("Authorization", "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"triageCompanyId\":\"" + companyId + "\",\"fullName\":\"Layla Haddad\"}"))
                .andExpect(status().isCreated()).andReturn());
        allowWrites(admin, true, false);
        String adminUserId = db.queryForObject("select id::text from app_lm_user where email = ?", String.class,
                "alok@" + domain);
        return new Firm(admin, adminUserId, projectId, companyId, candidate.get("id").asText(),
                candidate.get("personId").asText());
    }

    private void define(Firm firm, String target, String label, String type) throws Exception {
        mvc.perform(post("/api/v1/projects/" + firm.projectId + "/custom-columns")
                        .header("Authorization", "Bearer " + firm.admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"target\":\"%s\",\"label\":\"%s\",\"dataType\":\"%s\"}"
                                .formatted(target, label, type)))
                .andExpect(status().isCreated());
    }

    private String customFields(String candidateId) {
        return db.queryForObject("select custom_fields::text from app_lm_project_candidate where id = ?::uuid",
                String.class, candidateId);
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
