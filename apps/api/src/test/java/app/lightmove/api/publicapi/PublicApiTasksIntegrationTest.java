package app.lightmove.api.publicapi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.lightmove.api.FixtureJdbc;
import app.lightmove.api.IntegrationTest;
import app.lightmove.api.mcp.McpFlowSupport;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;

/**
 * Tasks over the public API and MCP: planned once per Idempotency-Key, for someone on the team, marked done by the
 * task's own people, and held to the position the route names. A workspace key plans and reads; changing a task is a
 * person's, so the key names one.
 */
@IntegrationTest
class PublicApiTasksIntegrationTest extends McpFlowSupport {

    @Autowired @FixtureJdbc JdbcTemplate db;

    @Test
    @DisplayName("a task is planned once per key, listed, and marked done, as the screens do it")
    void plansListsAndCompletes() throws Exception {
        Firm firm = firm();
        String key = keyOf(firm.admin, "tasks:write");
        String tasks = "/api/v1/public/projects/" + firm.projectId + "/candidates/" + firm.candidateId + "/tasks";
        String body = newTask(firm.adminUserId);

        JsonNode planned = expect(post(tasks).header("Idempotency-Key", "task-1"), key, body, 201);
        assertThat(planned.get("status").asText()).isEqualTo("open");
        assertThat(planned.get("assigneeUserId").asText()).isEqualTo(firm.adminUserId);
        assertThat(expect(post(tasks).header("Idempotency-Key", "task-1"), key, body, 201).get("id").asText())
                .as("the retry plans nothing twice").isEqualTo(planned.get("id").asText());
        assertThat(expect(get(tasks), key, null, 200).get("tasks")).hasSize(1);

        JsonNode done = expect(put("/api/v1/public/projects/" + firm.projectId + "/tasks/" + planned.get("id").asText()
                + "/status"), key, "{\"status\":\"done\"}", 200);
        assertThat(done.get("status").asText()).isEqualTo("done");
        assertThat(done.get("completedAt").isNull()).isFalse();
    }

    @Test
    @DisplayName("an assignee must be on the team, a read key plans nothing, and another position's task is not found")
    void keepsTheScreensRules() throws Exception {
        Firm firm = firm();
        String outsiderId = userIdOf(adminOf("other-" + domain), "alok@other-" + domain);
        String key = keyOf(firm.admin, "tasks:write");
        String tasks = "/api/v1/public/projects/" + firm.projectId + "/candidates/" + firm.candidateId + "/tasks";

        assertThat(expect(post(tasks), key, newTask(outsiderId), 400).get("code").asText())
                .isEqualTo("TASK_ASSIGNEE_NOT_ON_TEAM");
        String elsewhere = project(firm.admin, "Head of Retail");
        String taskId = expect(post(tasks), key, newTask(firm.adminUserId), 201).get("id").asText();
        assertThat(expect(put("/api/v1/public/projects/" + elsewhere + "/tasks/" + taskId + "/status"), key,
                "{\"status\":\"done\"}", 404).get("code").asText()).isEqualTo("NOT_FOUND");

        String reader = keyOf(firm.admin, "tasks:read");
        assertThat(expect(post(tasks), reader, newTask(firm.adminUserId), 403).get("requiredScope").asText())
                .isEqualTo("tasks:write");
    }

    @Test
    @DisplayName("a workspace key plans tasks as its account, and changes one only for a member it names")
    void workspaceKeyPlansAndActsForAMember() throws Exception {
        Firm firm = firm();
        String key = serviceKeyOf(firm.admin, "tasks:write");
        String tasks = "/api/v1/public/projects/" + firm.projectId + "/candidates/" + firm.candidateId + "/tasks";

        String taskId = expect(post(tasks), key, newTask(firm.adminUserId), 201).get("id").asText();
        String status = "/api/v1/public/projects/" + firm.projectId + "/tasks/" + taskId + "/status";
        assertThat(expect(put(status), key, "{\"status\":\"done\"}", 400).get("code").asText())
                .as("a task is a person's to change").isEqualTo("API_KEY_ON_BEHALF_OF_REQUIRED");
        assertThat(expect(put(status).header("Uncava-On-Behalf-Of", firm.adminUserId), key, "{\"status\":\"done\"}",
                200).get("status").asText()).isEqualTo("done");
    }

    @Test
    @DisplayName("an AI app lists, plans and completes tasks through the same capabilities")
    void overMcp() throws Exception {
        Firm firm = firm();
        allowWrites(firm.admin, false, true);
        String key = keyOf(firm.admin, "tasks:write", "mcp:use");

        JsonNode planned = resultOf(tool(key, "uncava_create_task", """
                {"positionId":"%s","candidateId":"%s","title":"Call about the board role","kind":"call",
                 "assigneeUserId":"%s","dueAt":"%s","idempotency_key":"mcp-task-1"}"""
                .formatted(firm.projectId, firm.candidateId, firm.adminUserId, tomorrow())));
        assertThat(resultOf(tool(key, "uncava_list_tasks", """
                {"positionId":"%s","candidateId":"%s"}""".formatted(firm.projectId, firm.candidateId)))
                .get("tasks")).hasSize(1);
        assertThat(resultOf(tool(key, "uncava_change_task_status", """
                {"positionId":"%s","taskId":"%s","status":"done"}"""
                .formatted(firm.projectId, planned.get("id").asText()))).get("status").asText()).isEqualTo("done");
    }

    private record Firm(String admin, String adminUserId, String projectId, String candidateId) {}

    private Firm firm() throws Exception {
        String admin = adminOf(domain);
        String projectId = project(admin, "Chief Financial Officer");
        String companyId = capture(admin, projectId, "ACWA Power");
        String candidateId = body(mvc.perform(post("/api/v1/projects/" + projectId + "/candidates")
                        .header("Authorization", "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"triageCompanyId\":\"" + companyId + "\",\"fullName\":\"Layla Haddad\"}"))
                .andExpect(status().isCreated()).andReturn()).get("id").asText();
        allowWrites(admin, true, false);
        return new Firm(admin, userIdOf(admin, "alok@" + domain), projectId, candidateId);
    }

    private String userIdOf(String token, String email) {
        return db.queryForObject("select id::text from app_lm_user where email = ?", String.class, email);
    }

    private static String newTask(String assigneeUserId) {
        return """
                {"title":"Call about the board role","kind":"call","assigneeUserId":"%s","dueAt":"%s"}"""
                .formatted(assigneeUserId, tomorrow());
    }

    private static String tomorrow() {
        return Instant.now().plus(1, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS).toString();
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
