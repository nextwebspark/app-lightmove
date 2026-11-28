package app.lightmove.api.publicapi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.lightmove.api.IntegrationTest;
import app.lightmove.api.mcp.McpFlowSupport;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;

/**
 * The deployment's switches for writes, off: a write route is a 404 and no write tool is listed, even in a workspace
 * whose admin allowed both doors — the deployment decides first.
 */
@IntegrationTest
@TestPropertySource(properties = {"lightmove.public-api.writes-enabled=false", "lightmove.mcp.writes-enabled=false"})
class ExternalWritesSwitchedOffIntegrationTest extends McpFlowSupport {

    @Test
    @DisplayName("every write route answers 404 and tools/list holds reads alone")
    void writesAreAbsent() throws Exception {
        String admin = adminOf(domain);
        String projectId = project(admin, "Chief Financial Officer");
        String candidateId = body(mvc.perform(post("/api/v1/projects/" + projectId + "/candidates")
                        .header("Authorization", "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"triageCompanyId":"%s","fullName":"Layla Haddad"}"""
                                .formatted(capture(admin, projectId, "ACWA Power"))))
                .andExpect(status().isCreated()).andReturn()).get("id").asText();
        mvc.perform(put("/api/v1/workspace/external-writes").header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"publicApi\":true,\"mcp\":true}"))
                .andExpect(status().isOk());
        String key = keyOf(admin, "candidates:write", "companies:write", "mcp:use");

        assertThat(body(mvc.perform(put("/api/v1/public/projects/" + projectId + "/candidates/" + candidateId
                                + "/status")
                        .header("Authorization", "Bearer " + key).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"contacted\"}"))
                .andExpect(status().isNotFound()).andReturn()).get("code").asText()).isEqualTo("NOT_FOUND");
        mvc.perform(put("/api/v1/public/projects/" + projectId + "/companies/" + UUID.randomUUID() + "/stage")
                        .header("Authorization", "Bearer " + key).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"stage\":\"declined\"}"))
                .andExpect(status().isNotFound());

        assertThat(rpc(key, LIST_TOOLS).at("/result/tools").valueStream().map(tool -> tool.get("name").asText()))
                .isNotEmpty()
                .noneMatch(name -> name.startsWith("uncava_change_") || name.startsWith("uncava_move_")
                        || name.startsWith("uncava_add_"));
    }
}
