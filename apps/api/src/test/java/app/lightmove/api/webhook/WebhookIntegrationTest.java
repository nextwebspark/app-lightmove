package app.lightmove.api.webhook;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.lightmove.api.FixtureJdbc;
import app.lightmove.api.IntegrationTest;
import app.lightmove.api.RecordingWebhookTransport;
import app.lightmove.api.mcp.McpFlowSupport;
import app.lightmove.api.core.tenant.WorkspaceScope;
import app.lightmove.api.webhook.model.WebhookDeliveryRow;
import app.lightmove.api.webhook.service.WebhookDeliveries;
import app.lightmove.api.webhook.service.WebhookDispatcher;
import app.lightmove.api.webhook.service.WebhookSigner;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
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
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;

/**
 * Webhooks out: an admin's endpoints, an event written with the change that raised it, sent signed, retried on
 * failure and switched off after too many, and never another workspace's.
 */
@IntegrationTest
class WebhookIntegrationTest extends McpFlowSupport {

    private static final String WEBHOOKS = "/api/v1/workspace/webhooks";

    @Autowired @FixtureJdbc JdbcTemplate db;
    @Autowired RecordingWebhookTransport transport;
    @Autowired WebhookDispatcher dispatcher;
    @Autowired WebhookDeliveries deliveries;
    @Autowired TransactionTemplate transactions;

    @AfterEach
    void resetTransport() {
        transport.reset();
    }

    @Test
    @DisplayName("an admin adds an endpoint and sees its secret once; a member may not; a bad address is refused")
    void adminManagesEndpoints() throws Exception {
        String admin = adminOf(domain);
        JsonNode created = expect(post(WEBHOOKS), admin, endpoint("https://hooks.example.com/uncava",
                "candidate.status_changed"), 201);
        String secret = created.get("secret").asText();
        assertThat(secret).startsWith("whsec_");
        String endpointId = created.at("/endpoint/id").asText();

        JsonNode listed = expect(get(WEBHOOKS), admin, null, 200);
        assertThat(listed).hasSize(1);
        assertThat(listed.get(0).has("secret")).as("the secret is answered once").isFalse();
        assertThat(db.queryForObject("select secret_ciphertext from app_lm_webhook_endpoint where id = ?::uuid",
                String.class, endpointId)).as("never stored raw").doesNotContain(secret.substring(6));

        assertThat(expect(post(WEBHOOKS), admin, endpoint("http://hooks.example.com/uncava",
                "candidate.status_changed"), 400).get("code").asText()).isEqualTo("VALIDATION_FAILED");
        assertThat(expect(post(WEBHOOKS), admin, endpoint("https://hooks.example.com/uncava", "note.added"), 400)
                .get("code").asText()).isEqualTo("VALIDATION_FAILED");
        assertThat(expect(post(WEBHOOKS), admin, endpoint("HTTPS://hooks.example.com/upper",
                "candidate.status_changed"), 201).at("/endpoint/url").asText())
                .as("a scheme in capitals is stored as https://").isEqualTo("https://hooks.example.com/upper");

        inviteAndAccept(admin, "Sara Al-Mansour", "sara@" + domain, "MEMBER");
        expect(get(WEBHOOKS), login("sara@" + domain), null, 403);

        String rotated = expect(post(WEBHOOKS + "/" + endpointId + "/secret"), admin, null, 200).get("secret")
                .asText();
        assertThat(rotated).startsWith("whsec_").isNotEqualTo(secret);
        expect(delete(WEBHOOKS + "/" + endpointId), admin, null, 204);
        assertThat(expect(get(WEBHOOKS), admin, null, 200)).hasSize(1);
    }

    @Test
    @DisplayName("a status changed on screen is sent, signed, naming who changed it and never the note")
    void sendsASignedEvent() throws Exception {
        Firm firm = firm();
        String host = "hooks-" + UUID.randomUUID() + ".example.com";
        String secret = expect(post(WEBHOOKS), firm.admin, endpoint("https://" + host + "/in",
                "candidate.status_changed"), 201).get("secret").asText();

        expect(patch("/api/v1/projects/" + firm.projectId + "/candidates/" + firm.candidateId), firm.admin,
                "{\"status\":\"contacted\"}", 200);
        dispatcher.dispatchDue(Instant.now());

        List<RecordingWebhookTransport.Sent> sent = transport.sentTo(host);
        assertThat(sent).hasSize(1);
        RecordingWebhookTransport.Sent delivery = sent.getFirst();
        String id = delivery.headers().get("webhook-id");
        long timestamp = Long.parseLong(delivery.headers().get("webhook-timestamp"));
        assertThat(delivery.headers().get("webhook-signature")).isEqualTo(WebhookSigner.sign(secret, id, timestamp,
                delivery.body().getBytes(StandardCharsets.UTF_8)));

        JsonNode event = json.readTree(delivery.body());
        assertThat(event.get("id").asText()).isEqualTo(id);
        assertThat(event.get("type").asText()).isEqualTo("candidate.status_changed");
        assertThat(event.at("/data/candidateId").asText()).isEqualTo(firm.candidateId);
        assertThat(event.at("/data/toStatus").asText()).isEqualTo("contacted");
        assertThat(event.at("/actor/kind").asText()).isEqualTo("USER");
        assertThat(event.at("/actor/via").asText()).isEqualTo("UNCAVA");
        assertThat(delivery.body()).doesNotContain("note");

        dispatcher.dispatchDue(Instant.now());
        assertThat(transport.sentTo(host)).as("a delivered event is sent once").hasSize(1);
    }

    @Test
    @DisplayName("a change through a key names its door, and another workspace's endpoint hears nothing")
    void namesTheDoorAndKeepsToItsWorkspace() throws Exception {
        Firm firm = firm();
        String host = "hooks-" + UUID.randomUUID() + ".example.com";
        expect(post(WEBHOOKS), firm.admin, endpoint("https://" + host + "/in", "candidate.status_changed"), 201);
        String otherHost = "hooks-" + UUID.randomUUID() + ".example.com";
        expect(post(WEBHOOKS), adminOf("other-" + domain), endpoint("https://" + otherHost + "/in",
                "candidate.status_changed"), 201);

        mvc.perform(put("/api/v1/workspace/external-writes").header("Authorization", "Bearer " + firm.admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"publicApi\":true,\"mcp\":false}"))
                .andExpect(status().isOk());
        String key = keyOf(firm.admin, "candidates:write");
        expect(put("/api/v1/public/projects/" + firm.projectId + "/candidates/" + firm.candidateId + "/status"), key,
                "{\"status\":\"contacted\"}", 200);
        dispatcher.dispatchDue(Instant.now());

        assertThat(json.readTree(transport.sentTo(host).getFirst().body()).at("/actor/via").asText())
                .isEqualTo("API_KEY_PERSONAL");
        assertThat(transport.sentTo(otherHost)).isEmpty();
    }

    @Test
    @DisplayName("a failed delivery is retried later, and an endpoint failing twenty in a row is switched off")
    void retriesThenSwitchesOff() throws Exception {
        Firm firm = firm();
        String host = "hooks-" + UUID.randomUUID() + ".example.com";
        String endpointId = expect(post(WEBHOOKS), firm.admin, endpoint("https://" + host + "/in",
                "candidate.status_changed"), 201).at("/endpoint/id").asText();
        transport.answer(url -> 503);

        expect(post(WEBHOOKS + "/" + endpointId + "/test"), firm.admin, null, 202);
        dispatcher.dispatchDue(Instant.now());
        JsonNode log = expect(get(WEBHOOKS + "/" + endpointId + "/deliveries"), firm.admin, null, 200);
        assertThat(log.get(0).get("status").asText()).isEqualTo("PENDING");
        assertThat(log.get(0).get("lastStatusCode").asInt()).isEqualTo(503);
        dispatcher.dispatchDue(Instant.now());
        assertThat(transport.sentTo(host)).as("not before its backoff").hasSize(1);

        db.update("update app_lm_webhook_endpoint set consecutive_failures = 19 where id = ?::uuid", endpointId);
        dispatcher.dispatchDue(Instant.now().plusSeconds(120));
        assertThat(expect(get(WEBHOOKS), firm.admin, null, 200).get(0).get("status").asText())
                .isEqualTo("DISABLED");

        // Its delivery still waiting is given up while the endpoint is off; only a finished one is sent again.
        dispatcher.dispatchDue(Instant.now().plusSeconds(3600));
        assertThat(transport.sentTo(host)).as("nothing goes to an endpoint switched off").hasSize(2);
        transport.answer(url -> 200);
        expect(patch(WEBHOOKS + "/" + endpointId), firm.admin, "{\"enabled\":true}", 200);
        String deliveryId = log.get(0).get("id").asText();
        expect(post(WEBHOOKS + "/" + endpointId + "/deliveries/" + deliveryId + "/redeliver"), firm.admin, null, 202);
        dispatcher.dispatchDue(Instant.now());
        assertThat(transport.sentTo(host)).hasSize(3);
        assertThat(transport.sentTo(host).get(2).headers().get("webhook-id"))
                .as("a redelivery keeps the event's id").isEqualTo(transport.sentTo(host).get(0).headers()
                        .get("webhook-id"));
    }

    @Test
    @DisplayName("an executive mapped from the talent pool is heard as one added, as one added on the form is")
    void hearsEveryDoorThatMapsSomeone() throws Exception {
        Firm firm = firm();
        String host = "hooks-" + UUID.randomUUID() + ".example.com";
        expect(post(WEBHOOKS), firm.admin, endpoint("https://" + host + "/in", "candidate.added"), 201);
        String elsewhere = project(firm.admin, "Head of Retail");
        String personId = db.queryForObject("select person_id::text from app_lm_project_candidate where id = ?::uuid",
                String.class, firm.candidateId);

        expect(post("/api/v1/candidates/bulk/position"), firm.admin,
                "{\"projectId\":\"%s\",\"personIds\":[\"%s\"]}".formatted(elsewhere, personId), 200);
        dispatcher.dispatchDue(Instant.now());

        List<RecordingWebhookTransport.Sent> sent = transport.sentTo(host);
        assertThat(sent).hasSize(1);
        assertThat(json.readTree(sent.getFirst().body()).at("/data/positionId").asText()).isEqualTo(elsewhere);
        assertThat(json.readTree(sent.getFirst().body()).at("/data/personId").asText()).isEqualTo(personId);
    }

    @Test
    @DisplayName("an answer to a claim that lapsed and was taken again never overwrites the newer claim's outcome")
    void fencesAnOutcomeOnItsClaim() throws Exception {
        Firm firm = firm();
        String endpointId = expect(post(WEBHOOKS), firm.admin, endpoint("https://hooks.example.com/fenced",
                "candidate.status_changed"), 201).at("/endpoint/id").asText();
        expect(post(WEBHOOKS + "/" + endpointId + "/test"), firm.admin, null, 202);
        UUID workspaceId = UUID.fromString(db.queryForObject(
                "select workspace_id::text from app_lm_webhook_endpoint where id = ?::uuid", String.class, endpointId));

        WebhookDeliveryRow claimed = WorkspaceScope.call(workspaceId, () -> transactions.execute(status ->
                deliveries.claimDue(workspaceId, Instant.now(), WebhookDispatcher.LEASE, 20).getFirst()));
        db.update("update app_lm_webhook_delivery set attempts = attempts + 1 where id = ?::uuid",
                claimed.id().toString());

        Boolean recorded = WorkspaceScope.call(workspaceId, () -> transactions.execute(status ->
                deliveries.delivered(claimed, 200, Instant.now())));
        assertThat(recorded).as("the claim was taken again since").isFalse();
        assertThat(db.queryForObject("select status from app_lm_webhook_delivery where id = ?::uuid", String.class,
                claimed.id().toString())).isEqualTo("SENDING");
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

    private static String endpoint(String url, String event) {
        return "{\"url\":\"%s\",\"events\":[\"%s\"]}".formatted(url, event);
    }

    private JsonNode expect(MockHttpServletRequestBuilder request, String token, String json, int expected)
            throws Exception {
        request.header("Authorization", "Bearer " + token);
        if (json != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(json);
        }
        MvcResult answered = mvc.perform(request).andReturn();
        assertThat(answered.getResponse().getStatus()).as(answered.getResponse().getContentAsString())
                .isEqualTo(expected);
        return answered.getResponse().getContentAsString().isEmpty() ? null : body(answered);
    }
}
