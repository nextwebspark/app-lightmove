package app.lightmove.api.publicapi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.lightmove.api.ApolloUniverse;
import app.lightmove.api.FixtureJdbc;
import app.lightmove.api.IntegrationTest;
import app.lightmove.api.mcp.McpFlowSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;

/**
 * Finding companies in the market for a position and filing them into it, over the public API and MCP: the stage
 * each already holds, Strategy's own skip rules, and one add per Idempotency-Key.
 */
@IntegrationTest
class PublicApiMarketIntegrationTest extends McpFlowSupport {

    @Autowired @FixtureJdbc JdbcTemplate db;

    @BeforeEach
    void market() {
        ApolloUniverse universe = new ApolloUniverse(db);
        universe.reset();
        universe.company("m1", "Aurora Desalination").country("Saudi Arabia").employees(1_200).insert();
        universe.company("m2", "Aurora Logistics").country("United Arab Emirates").employees(300).insert();
        universe.company("m3", "Borealis Power").country("Qatar").insert();
    }

    @Test
    @DisplayName("a key finds market companies, files them once, and then sees the stage the position holds them at")
    void searchesAndAdds() throws Exception {
        String admin = adminOf(domain);
        String projectId = project(admin, "Chief Financial Officer");
        allowWrites(admin, true, false);
        String key = keyOf(admin, "companies:write");
        String base = "/api/v1/public/projects/" + projectId;

        JsonNode found = read(key, base + "/market/companies?q=Aurora");
        assertThat(found.get("companies").valueStream().map(company -> company.get("name").asText()))
                .containsExactlyInAnyOrder("Aurora Desalination", "Aurora Logistics");
        assertThat(found.get("companies").valueStream().map(company -> company.get("positionStage").isNull()))
                .containsOnly(true);

        String body = "{\"apolloAccountIds\":[\"m1\",\"m2\",\"m1\"],\"stage\":\"shortlisted\"}";
        JsonNode added = add(key, base, "add-1", body, "false");
        assertThat(added.get("added").asInt()).isEqualTo(2);
        assertThat(added.get("skipped").asInt()).isZero();
        assertThat(add(key, base, "add-1", body, "true")).as("the retry answers the first add").isEqualTo(added);

        assertThat(read(key, base + "/market/companies?q=Aurora").get("companies").valueStream()
                .map(company -> company.get("positionStage").asText())).containsOnly("shortlisted");
        JsonNode again = add(key, base, "add-2", "{\"apolloAccountIds\":[\"m1\"]}", "false");
        assertThat(again.get("added").asInt()).isZero();
        assertThat(again.get("skipped").asInt()).as("already held, never refiled").isEqualTo(1);
    }

    @Test
    @DisplayName("reading the market needs companies:read alone, filing needs companies:write, and a short query reads nothing")
    void scopes() throws Exception {
        String admin = adminOf(domain);
        String projectId = project(admin, "Chief Financial Officer");
        allowWrites(admin, true, false);
        String reader = keyOf(admin, "companies:read");
        String base = "/api/v1/public/projects/" + projectId;

        assertThat(read(reader, base + "/market/companies?q=A").get("companies")).isEmpty();
        assertThat(read(reader, base + "/market/companies?q=Borealis").at("/companies/0/apolloAccountId").asText())
                .isEqualTo("m3");
        MvcResult refused = mvc.perform(post(base + "/companies").header("Authorization", "Bearer " + reader)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"apolloAccountIds\":[\"m3\"]}"))
                .andExpect(status().isForbidden()).andReturn();
        assertThat(body(refused).get("requiredScope").asText()).isEqualTo("companies:write");
        mvc.perform(post(base + "/companies").header("Authorization", "Bearer " + reader)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"apolloAccountIds\":[]}"))
                .andExpect(status().is4xxClientError());
    }

    @Test
    @DisplayName("an AI app searches the market and files from it, once per idempotency_key")
    void overMcp() throws Exception {
        String admin = adminOf(domain);
        String projectId = project(admin, "Chief Financial Officer");
        allowWrites(admin, false, true);
        String key = keyOf(admin, "companies:write", "mcp:use");

        JsonNode found = resultOf(tool(key, "uncava_search_market",
                "{\"positionId\":\"" + projectId + "\",\"query\":\"Borealis\"}"));
        assertThat(found.at("/companies/0/apolloAccountId").asText()).isEqualTo("m3");
        String arguments = "{\"positionId\":\"" + projectId + "\",\"apolloAccountIds\":[\"m3\"],"
                + "\"idempotency_key\":\"mcp-add-1\"}";
        assertThat(resultOf(tool(key, "uncava_add_companies", arguments)).get("added").asInt()).isEqualTo(1);
        assertThat(resultOf(tool(key, "uncava_add_companies", arguments)).get("added").asInt())
                .as("the retry answers the first add").isEqualTo(1);
        assertThat(db.queryForObject("select count(*) from app_lm_project_triage_company where project_id = ?::uuid",
                Integer.class, projectId)).isEqualTo(1);
    }

    private JsonNode add(String key, String base, String idempotencyKey, String json, String replayed)
            throws Exception {
        MvcResult answered = mvc.perform(post(base + "/companies").header("Authorization", "Bearer " + key)
                        .header("Idempotency-Key", idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isCreated()).andReturn();
        assertThat(answered.getResponse().getHeader("Idempotent-Replayed")).isEqualTo(replayed);
        return body(answered);
    }

    private JsonNode read(String key, String url) throws Exception {
        return body(mvc.perform(get(url).header("Authorization", "Bearer " + key))
                .andExpect(status().isOk()).andReturn());
    }

    private void allowWrites(String admin, boolean publicApi, boolean mcp) throws Exception {
        mvc.perform(put("/api/v1/workspace/external-writes").header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"publicApi\":%s,\"mcp\":%s}".formatted(publicApi, mcp)))
                .andExpect(status().isOk());
    }
}
