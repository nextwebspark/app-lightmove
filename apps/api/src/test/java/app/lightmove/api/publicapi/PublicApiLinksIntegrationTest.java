package app.lightmove.api.publicapi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.lightmove.api.IntegrationTest;
import app.lightmove.api.mcp.McpFlowSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;

/**
 * Links into Uncava for what a key or an agent may not do: built only for a record of the position, and to the screen
 * the SPA opens for it.
 */
@IntegrationTest
class PublicApiLinksIntegrationTest extends McpFlowSupport {

    @Test
    @DisplayName("a link to email an executive opens their drawer at Outreach, and a company's opens its stage")
    void linksToTheScreen() throws Exception {
        String admin = adminOf(domain);
        String projectId = project(admin, "Chief Financial Officer");
        String companyId = capture(admin, projectId, "ACWA Power");
        String candidateId = candidate(admin, projectId, companyId);
        String key = keyOf(admin, "projects:read");

        JsonNode email = link(key, projectId, "action=send_email&candidateId=" + candidateId, 200);
        assertThat(email.get("action").asText()).isEqualTo("send_email");
        assertThat(email.get("url").asText())
                .endsWith("/projects/" + projectId + "/pipeline?candidate=" + candidateId + "&section=outreach");
        assertThat(link(key, projectId, "action=open_company&companyId=" + companyId, 200).get("url").asText())
                .endsWith("/projects/" + projectId + "/companies/universe?company=" + companyId);
        assertThat(link(key, projectId, "action=import_spreadsheet", 200).get("url").asText())
                .endsWith("/projects/" + projectId + "/companies/universe?import=1");
    }

    @Test
    @DisplayName("no link for another position's executive, for an action that names nobody, or for an unknown action")
    void refusesWhatItCannotLinkTo() throws Exception {
        String admin = adminOf(domain);
        String projectId = project(admin, "Chief Financial Officer");
        String elsewhere = project(admin, "Head of Retail");
        String candidateId = candidate(admin, elsewhere, capture(admin, elsewhere, "ACWA Power"));
        String key = keyOf(admin, "projects:read");

        assertThat(link(key, projectId, "action=send_email&candidateId=" + candidateId, 404).get("code").asText())
                .isEqualTo("NOT_FOUND");
        assertThat(link(key, projectId, "action=send_email", 400).get("code").asText())
                .isEqualTo("VALIDATION_FAILED");
        assertThat(link(key, projectId, "action=delete_everything", 400).get("code").asText())
                .isEqualTo("VALIDATION_FAILED");
        assertThat(link(keyOf(admin, "companies:read"), projectId, "action=open_position", 403)
                .get("requiredScope").asText()).isEqualTo("projects:read");
    }

    @Test
    @DisplayName("an AI app is given the same link for what no tool does")
    void overMcp() throws Exception {
        String admin = adminOf(domain);
        String projectId = project(admin, "Chief Financial Officer");
        String candidateId = candidate(admin, projectId, capture(admin, projectId, "ACWA Power"));
        String key = keyOf(admin, "projects:read", "mcp:use");

        JsonNode link = resultOf(tool(key, "uncava_link_to_screen", """
                {"positionId":"%s","action":"book_meeting","candidateId":"%s"}""".formatted(projectId, candidateId)));
        assertThat(link.get("url").asText()).endsWith("?candidate=" + candidateId + "&section=meetings");
    }

    private String candidate(String admin, String projectId, String companyId) throws Exception {
        return body(mvc.perform(post("/api/v1/projects/" + projectId + "/candidates")
                        .header("Authorization", "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"triageCompanyId\":\"" + companyId + "\",\"fullName\":\"Layla Haddad\"}"))
                .andExpect(status().isCreated()).andReturn()).get("id").asText();
    }

    private JsonNode link(String key, String projectId, String query, int expected) throws Exception {
        MvcResult answered = mvc.perform(get("/api/v1/public/projects/" + projectId + "/links?" + query)
                .header("Authorization", "Bearer " + key)).andReturn();
        assertThat(answered.getResponse().getStatus()).as(answered.getResponse().getContentAsString())
                .isEqualTo(expected);
        return body(answered);
    }
}
