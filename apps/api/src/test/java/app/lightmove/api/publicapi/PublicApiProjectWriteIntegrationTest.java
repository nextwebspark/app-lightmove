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
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;

/**
 * Opening positions over the public API and MCP: once per Idempotency-Key, its client held or made with it, its opener
 * its lead, as on screen. A workspace key opens one only for a member it names, who then leads it.
 */
@IntegrationTest
class PublicApiProjectWriteIntegrationTest extends McpFlowSupport {

    private static final String PROJECTS = "/api/v1/public/projects";

    @Autowired @FixtureJdbc JdbcTemplate db;

    @Test
    @DisplayName("a key opens a position once per key, with a new client, and its owner leads it")
    void opensAPosition() throws Exception {
        String admin = adminOf(domain);
        allowWrites(admin);
        String key = keyOf(admin, "projects:write");
        String body = "{\"title\":\"Group CFO\",\"newClientName\":\"Group Finance\",\"targetDate\":\"2027-03-31\"}";

        MvcResult opened = send(post(PROJECTS).header("Idempotency-Key", "open-1"), key, body, 201);
        JsonNode project = body(opened);
        assertThat(project.get("title").asText()).isEqualTo("Group CFO");
        assertThat(project.get("clientName").asText()).isEqualTo("Group Finance");
        assertThat(opened.getResponse().getHeader(HttpHeaders.LOCATION)).endsWith(PROJECTS + "/" + project.get("id").asText());
        assertThat(body(send(post(PROJECTS).header("Idempotency-Key", "open-1"), key, body, 201)).get("id").asText())
                .as("the retry opens nothing twice").isEqualTo(project.get("id").asText());
        assertThat(db.queryForObject("""
                select count(*) from app_lm_project_member pm join app_lm_project_member_role r on r.project_member_id = pm.id
                join app_lm_role role on role.id = r.role_id
                where pm.project_id = ?::uuid and role.name = 'LEAD'""", Integer.class, project.get("id").asText()))
                .as("its opener leads it").isEqualTo(1);

        assertThat(body(send(put(PROJECTS + "/" + project.get("id").asText() + "/target-date"), key,
                "{\"targetDate\":\"2027-06-30\"}", 200)).get("id").asText()).isEqualTo(project.get("id").asText());
    }

    @Test
    @DisplayName("a client is named once, a workspace key opens only for a member, and only the team edits it")
    void keepsTheScreensRules() throws Exception {
        String admin = adminOf(domain);
        allowWrites(admin);
        String key = keyOf(admin, "projects:write");
        String clientId = body(send(post(PROJECTS), key,
                "{\"title\":\"Head of Retail\",\"newClientName\":\"Retail\"}", 201)).get("clientId").asText();

        send(post(PROJECTS), key, "{\"title\":\"COO\"}", 400);
        send(post(PROJECTS), key, "{\"title\":\"COO\",\"clientId\":\"" + clientId + "\",\"newClientName\":\"X\"}",
                400);
        String coo = body(send(post(PROJECTS), key, "{\"title\":\"COO\",\"clientId\":\"" + clientId + "\"}", 201))
                .get("id").asText();

        String service = serviceKeyOf(admin, "projects:write");
        assertThat(body(send(post(PROJECTS), service, "{\"title\":\"CTO\",\"clientId\":\"" + clientId + "\"}", 400))
                .get("code").asText()).isEqualTo("API_KEY_ON_BEHALF_OF_REQUIRED");
        String adminId = db.queryForObject("select id::text from app_lm_user where email = ?", String.class,
                "alok@" + domain);
        send(post(PROJECTS).header("Uncava-On-Behalf-Of", adminId), service,
                "{\"title\":\"CTO\",\"clientId\":\"" + clientId + "\"}", 201);

        String sara = seatedResearcher(admin, project(admin, "Head of Legal"));
        String saraKey = keyOf(sara, "projects:write");
        assertThat(body(send(put(PROJECTS + "/" + coo + "/target-date"), saraKey, "{\"targetDate\":\"2027-01-01\"}",
                403)).get("code").asText()).as("Sara has no seat on the COO search").isEqualTo("FORBIDDEN");
    }

    @Test
    @DisplayName("an AI app opens a position and sets its date through the same capabilities")
    void overMcp() throws Exception {
        String admin = adminOf(domain);
        mvc.perform(put("/api/v1/workspace/external-writes").header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"publicApi\":false,\"mcp\":true}"))
                .andExpect(status().isOk());
        String key = keyOf(admin, "projects:write", "mcp:use");

        JsonNode opened = resultOf(tool(key, "uncava_create_position",
                "{\"title\":\"Group CFO\",\"newClientName\":\"Group Finance\",\"idempotency_key\":\"mcp-open-1\"}"));
        String positionId = opened.get("id").asText();
        assertThat(resultOf(tool(key, "uncava_set_position_target_date",
                "{\"positionId\":\"" + positionId + "\",\"targetDate\":\"2027-03-31\"}")).get("id").asText())
                .isEqualTo(positionId);
        assertThat(body(mvc.perform(get(PROJECTS + "/" + positionId).header("Authorization", "Bearer " + key))
                .andExpect(status().isOk()).andReturn()).toString()).contains("2027-03-31");
    }

    private MvcResult send(MockHttpServletRequestBuilder request, String key, String json, int expected)
            throws Exception {
        MvcResult answered = mvc.perform(request.header("Authorization", "Bearer " + key)
                .contentType(MediaType.APPLICATION_JSON).content(json)).andReturn();
        assertThat(answered.getResponse().getStatus()).as(answered.getResponse().getContentAsString())
                .isEqualTo(expected);
        return answered;
    }

    private void allowWrites(String admin) throws Exception {
        mvc.perform(put("/api/v1/workspace/external-writes").header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"publicApi\":true,\"mcp\":false}"))
                .andExpect(status().isOk());
    }
}
