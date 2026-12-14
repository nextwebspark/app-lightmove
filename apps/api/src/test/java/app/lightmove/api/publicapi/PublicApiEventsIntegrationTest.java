package app.lightmove.api.publicapi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.lightmove.api.FixtureJdbc;
import app.lightmove.api.IntegrationTest;
import app.lightmove.api.RecordingWebhookTransport;
import app.lightmove.api.mcp.McpFlowSupport;
import app.lightmove.api.webhook.service.WebhookDispatcher;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;

/**
 * The event feed: every change logged whether or not an endpoint listens, read back newest or oldest first, each type
 * under its record's scope, a person hearing only the positions they work, and the log kept 30 days.
 */
@IntegrationTest
class PublicApiEventsIntegrationTest extends McpFlowSupport {

    private static final String EVENTS = "/api/v1/public/events";

    @Autowired @FixtureJdbc JdbcTemplate db;
    @Autowired RecordingWebhookTransport transport;
    @Autowired WebhookDispatcher dispatcher;

    @AfterEach
    void resetTransport() {
        transport.reset();
    }

    @Test
    @DisplayName("a change is logged with no endpoint listening, and the feed answers it newest first")
    void answersTheLogNewestFirst() throws Exception {
        Firm firm = firm();
        changeStatus(firm, "contacted");
        String key = keyOf(firm.admin, "projects:read", "candidates:read");

        JsonNode events = expect(get(EVENTS), key, 200).get("events");
        assertThat(typesOf(events)).containsExactly("candidate.status_changed", "candidate.added", "position.created");
        JsonNode newest = events.get(0);
        assertThat(newest.at("/data/candidateId").asText()).isEqualTo(firm.candidateId);
        assertThat(newest.at("/data/toStatus").asText()).isEqualTo("contacted");
        assertThat(newest.at("/actor/kind").asText()).isEqualTo("USER");
        assertThat(newest.at("/actor/via").asText()).isEqualTo("UNCAVA");

        assertThat(typesOf(expect(get(EVENTS).param("order", "oldest").param("limit", "2"), key, 200)
                .get("events"))).containsExactly("position.created", "candidate.added");
        assertThat(typesOf(expect(get(EVENTS).param("types", "candidate.added,position.created"), key, 200)
                .get("events"))).containsExactly("candidate.added", "position.created");
        assertThat(typesOf(expect(get(EVENTS).param("since", newest.get("occurredAt").asText()), key, 200)
                .get("events"))).as("since is inclusive").containsExactly("candidate.status_changed");
        Instant after = Instant.parse(newest.get("occurredAt").asText()).plusMillis(1);
        assertThat(expect(get(EVENTS).param("since", after.toString()), key, 200).get("events")).isEmpty();
    }

    @Test
    @DisplayName("an event a webhook delivers is the same event the feed answers, under the same id")
    void sharesTheDeliverysId() throws Exception {
        Firm firm = firm();
        String host = "hooks-" + UUID.randomUUID() + ".example.com";
        mvc.perform(post("/api/v1/workspace/webhooks").header("Authorization", "Bearer " + firm.admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"https://%s/in\",\"events\":[\"candidate.status_changed\"]}"
                                .formatted(host)))
                .andExpect(status().isCreated());
        changeStatus(firm, "contacted");
        dispatcher.dispatchDue(Instant.now());

        List<RecordingWebhookTransport.Sent> sent = transport.sentTo(host);
        assertThat(sent).hasSize(1);
        JsonNode logged = expect(get(EVENTS).param("types", "candidate.status_changed"),
                serviceKeyOf(firm.admin, "projects:read", "candidates:read"), 200).get("events");
        assertThat(logged).hasSize(1);
        assertThat(logged.get(0).get("id").asText()).isEqualTo(sent.getFirst().headers().get("webhook-id"));
        assertThat(json.readTree(sent.getFirst().body())).isEqualTo(logged.get(0));
    }

    @Test
    @DisplayName("each type is read under its record's scope, and the feed itself under projects:read")
    void readsEachTypeUnderItsScope() throws Exception {
        Firm firm = firm();
        String positionsOnly = keyOf(firm.admin, "projects:read");

        assertThat(typesOf(expect(get(EVENTS), positionsOnly, 200).get("events")))
                .as("a type the key may not read is left out").containsExactly("position.created");
        assertThat(expect(get(EVENTS).param("types", "candidate.added"), positionsOnly, 403).get("requiredScope")
                .asText()).isEqualTo("candidates:read");
        assertThat(expect(get(EVENTS), keyOf(firm.admin, "candidates:read"), 403).get("requiredScope").asText())
                .isEqualTo("projects:read");
    }

    @Test
    @DisplayName("a person hears the positions they work; a workspace key hears every one")
    void hearsThePositionsTheReaderWorks() throws Exception {
        String admin = adminOf(domain);
        String worked = project(admin, "Chief Financial Officer");
        String notWorked = project(admin, "Head of Retail");
        String researcher = seatedResearcher(admin, worked);
        String researchersKey = keyOf(researcher, "projects:read");

        JsonNode heard = expect(get(EVENTS), researchersKey, 200).get("events");
        assertThat(heard).hasSize(1);
        assertThat(heard.get(0).at("/data/positionId").asText()).isEqualTo(worked);
        assertThat(expect(get(EVENTS).param("positionId", notWorked), researchersKey, 200).get("events"))
                .as("a position the reader cannot work answers nothing, never a refusal").isEmpty();

        String workspaceKey = serviceKeyOf(admin, "projects:read");
        assertThat(expect(get(EVENTS), workspaceKey, 200).get("events")).hasSize(2);
        assertThat(expect(get(EVENTS).param("positionId", notWorked), workspaceKey, 200).get("events"))
                .hasSize(1);

        String stranger = serviceKeyOf(adminOf("other-" + domain), "projects:read");
        assertThat(expect(get(EVENTS).param("positionId", worked), stranger, 200).get("events"))
                .as("another workspace's position").isEmpty();
    }

    @Test
    @DisplayName("an unknown type, order or limit, or a since that is no instant, is refused")
    void refusesBadParameters() throws Exception {
        String key = keyOf(adminOf(domain), "projects:read", "candidates:read");

        assertThat(expect(get(EVENTS).param("types", "note.added"), key, 400).get("code").asText())
                .isEqualTo("VALIDATION_FAILED");
        expect(get(EVENTS).param("order", "sideways"), key, 400);
        expect(get(EVENTS).param("limit", "0"), key, 400);
        expect(get(EVENTS).param("limit", "101"), key, 400);
        expect(get(EVENTS).param("since", "yesterday"), key, 400);
    }

    @Test
    @DisplayName("an event older than 30 days is purged with the deliveries")
    void purgesAfterThirtyDays() throws Exception {
        Firm firm = firm();
        String key = keyOf(firm.admin, "projects:read", "candidates:read");
        db.update("update app_lm_integration_event set occurred_at = now() - interval '31 days' "
                + "where position_id = ?::uuid and event_type = 'position.created'", firm.projectId);

        dispatcher.purge();

        assertThat(typesOf(expect(get(EVENTS), key, 200).get("events"))).containsExactly("candidate.added");
    }

    private record Firm(String admin, String projectId, String candidateId) {}

    private Firm firm() throws Exception {
        String admin = adminOf(domain);
        String projectId = project(admin, "Chief Financial Officer");
        String companyId = capture(admin, projectId, "ACWA Power");
        String candidateId = body(mvc.perform(post("/api/v1/projects/" + projectId + "/candidates")
                        .header("Authorization", "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"triageCompanyId\":\"" + companyId + "\",\"fullName\":\"Layla Haddad\"}"))
                .andExpect(status().isCreated()).andReturn()).get("id").asText();
        return new Firm(admin, projectId, candidateId);
    }

    private void changeStatus(Firm firm, String toStatus) throws Exception {
        mvc.perform(patch("/api/v1/projects/" + firm.projectId + "/candidates/" + firm.candidateId)
                        .header("Authorization", "Bearer " + firm.admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"%s\"}".formatted(toStatus)))
                .andExpect(status().isOk());
    }

    private JsonNode expect(MockHttpServletRequestBuilder request, String key, int expected) throws Exception {
        MvcResult answered = mvc.perform(request.header("Authorization", "Bearer " + key)).andReturn();
        assertThat(answered.getResponse().getStatus()).as(answered.getResponse().getContentAsString())
                .isEqualTo(expected);
        return body(answered);
    }

    private static List<String> typesOf(JsonNode events) {
        List<String> types = new ArrayList<>();
        events.forEach(event -> types.add(event.get("type").asText()));
        return types;
    }
}
