package app.lightmove.api.publicapi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import app.lightmove.api.IntegrationTest;
import app.lightmove.api.mcp.McpFlowSupport;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;

/**
 * The values an integration's pickers offer: the pipeline's statuses and reasons, the workspace's staff, its client
 * records and a position's team, each read by a personal key and a workspace key alike.
 */
@IntegrationTest
class PublicApiLookupsIntegrationTest extends McpFlowSupport {

    @Test
    @DisplayName("the statuses come in the pipeline's order, each reason naming the statuses it goes with")
    void listsStatusesAndReasons() throws Exception {
        String admin = adminOf(domain);
        JsonNode found = expect(get("/api/v1/public/statuses"), keyOf(admin, "candidates:read"), 200);

        List<String> keys = textsOf(found.get("statuses"), "key");
        assertThat(keys).contains("identified", "contacted", "notInterested");
        assertThat(keys.indexOf("identified")).isLessThan(keys.indexOf("contacted"));
        assertThat(found.get("reasons")).isNotEmpty();
        for (JsonNode reason : found.get("reasons")) {
            assertThat(keys).as("a reason names statuses of the pipeline").containsAll(textsOf(reason.get("statuses"),
                    null));
        }
        assertThat(expect(get("/api/v1/public/statuses"), serviceKeyOf(admin, "candidates:read"), 200)
                .get("statuses")).as("a workspace key reads them as itself").hasSize(keys.size());
        assertThat(expect(get("/api/v1/public/statuses"), keyOf(admin, "projects:read"), 403).get("requiredScope")
                .asText()).isEqualTo("candidates:read");
    }

    @Test
    @DisplayName("the members are the active staff, never a client representative or a key's service account")
    void listsStaff() throws Exception {
        String admin = adminOf(domain);
        inviteAndAccept(admin, "Sara Al-Mansour", "sara@" + domain, "MEMBER");
        clientRepresentative(admin, "Omar Khalid", "omar@client-" + domain);
        String workspaceKey = serviceKeyOf(admin, "projects:read");

        JsonNode members = expect(get("/api/v1/public/members"), workspaceKey, 200).get("members");
        assertThat(textsOf(members, "name")).containsExactly("Alok Kumar", "Sara Al-Mansour");
        assertThat(textsOf(members, "email")).containsExactly("alok@" + domain, "sara@" + domain);
        assertThat(expect(get("/api/v1/public/members"), keyOf(admin, "projects:read"), 200).get("members"))
                .hasSize(2);
    }

    @Test
    @DisplayName("the client records are listed by name, narrowed by what the name contains")
    void listsClients() throws Exception {
        String admin = adminOf(domain);
        project(admin, "Chief Financial Officer");
        String key = keyOf(admin, "projects:read");

        assertThat(expect(get("/api/v1/public/clients"), key, 200).get("clients")).hasSize(1);
        assertThat(expect(get("/api/v1/public/clients").param("q", "CLIENT"), key, 200).get("clients"))
                .as("ignoring case").hasSize(1);
        assertThat(expect(get("/api/v1/public/clients").param("q", "nobody by this name"), key, 200)
                .get("clients")).isEmpty();
    }

    @Test
    @DisplayName("a position's team is its staff seats, and another workspace's position is not found")
    void listsTeam() throws Exception {
        String admin = adminOf(domain);
        String projectId = project(admin, "Chief Financial Officer");
        seatedResearcher(admin, projectId);

        JsonNode team = expect(get("/api/v1/public/projects/" + projectId + "/team"),
                keyOf(admin, "projects:read"), 200).get("team");
        assertThat(textsOf(team, "name")).containsExactlyInAnyOrder("Alok Kumar", "Sara Al-Mansour");
        for (JsonNode member : team) {
            String role = member.get("roles").get(0).asText();
            assertThat(role).isEqualTo(member.get("name").asText().equals("Alok Kumar") ? "LEAD" : "RESEARCHER");
        }

        String stranger = adminOf("other-" + domain);
        assertThat(expect(get("/api/v1/public/projects/" + projectId + "/team"),
                serviceKeyOf(stranger, "projects:read"), 404).get("code").asText()).isEqualTo("NOT_FOUND");
    }

    private JsonNode expect(MockHttpServletRequestBuilder request, String key, int expected) throws Exception {
        MvcResult answered = mvc.perform(request.header("Authorization", "Bearer " + key)).andReturn();
        assertThat(answered.getResponse().getStatus()).as(answered.getResponse().getContentAsString())
                .isEqualTo(expected);
        return body(answered);
    }

    private static List<String> textsOf(JsonNode array, String field) {
        List<String> texts = new ArrayList<>();
        array.forEach(element -> texts.add(field == null ? element.asText() : element.get(field).asText()));
        return texts;
    }
}
