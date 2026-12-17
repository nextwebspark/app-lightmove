package app.lightmove.api.publicapi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.lightmove.api.FixtureJdbc;
import app.lightmove.api.IntegrationTest;
import app.lightmove.api.RecordingWebhookTransport;
import app.lightmove.api.mcp.McpFlowSupport;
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
import tools.jackson.databind.JsonNode;

/**
 * An automation tool's own webhook: registered and removed through its key, hearing only what the key reads, sent
 * signed by the admin endpoints' machinery, and gone with its key or when its address answers 410.
 */
@IntegrationTest
class PublicApiWebhookSubscriptionsIntegrationTest extends McpFlowSupport {

    private static final String SUBSCRIPTIONS = "/api/v1/public/webhook-subscriptions";

    @Autowired @FixtureJdbc JdbcTemplate db;
    @Autowired RecordingWebhookTransport transport;
    @Autowired WebhookDispatcher dispatcher;

    @AfterEach
    void resetTransport() {
        transport.reset();
    }

    @Test
    @DisplayName("a key subscribes, reads its subscription back without the secret, and removes it")
    void subscribesAndUnsubscribes() throws Exception {
        String key = keyOf(adminOf(domain), "webhooks:subscribe", "candidates:read");

        MvcResult created = mvc.perform(post(SUBSCRIPTIONS).header("Authorization", "Bearer " + key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(subscription("https://hooks.example.com/n8n", "candidate.status_changed")))
                .andExpect(status().isCreated()).andReturn();
        JsonNode body = body(created);
        String id = body.get("id").asText();
        assertThat(body.get("secret").asText()).startsWith("whsec_");
        assertThat(created.getResponse().getHeader("Location")).isEqualTo(SUBSCRIPTIONS + "/" + id);

        JsonNode read = expect(get(SUBSCRIPTIONS + "/" + id), key, 200);
        assertThat(read.get("url").asText()).isEqualTo("https://hooks.example.com/n8n");
        assertThat(read.has("secret")).isFalse();
        assertThat(expect(get(SUBSCRIPTIONS), key, 200).get("subscriptions")).hasSize(1);

        expect(delete(SUBSCRIPTIONS + "/" + id), key, 204);
        expect(get(SUBSCRIPTIONS + "/" + id), key, 404);
    }

    @Test
    @DisplayName("subscribing needs webhooks:subscribe and each event's read scope, and an https address")
    void refusesWhatTheKeyCannotRead() throws Exception {
        String admin = adminOf(domain);
        assertThat(expect(post(SUBSCRIPTIONS), keyOf(admin, "candidates:read"),
                subscription("https://hooks.example.com/in", "candidate.added"), 403).get("requiredScope").asText())
                .isEqualTo("webhooks:subscribe");
        String key = keyOf(admin, "webhooks:subscribe", "projects:read");
        assertThat(expect(post(SUBSCRIPTIONS), key, subscription("https://hooks.example.com/in", "candidate.added"),
                403).get("requiredScope").asText()).isEqualTo("candidates:read");
        assertThat(expect(post(SUBSCRIPTIONS), key, subscription("http://hooks.example.com/in", "position.created"),
                400).get("code").asText()).isEqualTo("VALIDATION_FAILED");
        expect(post(SUBSCRIPTIONS), key, subscription("https://hooks.example.com/in", "note.added"), 400);
        expect(post(SUBSCRIPTIONS), key, "{\"url\":\"https://hooks.example.com/in\",\"events\":[]}", 400);
    }

    @Test
    @DisplayName("a delivery is signed with the subscription's secret, and another key cannot see or remove it")
    void deliversSignedAndKeepsToItsKey() throws Exception {
        Firm firm = firm();
        String host = host();
        String key = keyOf(firm.admin, "webhooks:subscribe", "candidates:read");
        JsonNode created = expect(post(SUBSCRIPTIONS), key, subscription("https://" + host + "/in",
                "candidate.status_changed"), 201);

        changeStatus(firm, "contacted");
        dispatcher.dispatchDue(Instant.now());

        List<RecordingWebhookTransport.Sent> sent = transport.sentTo(host);
        assertThat(sent).hasSize(1);
        RecordingWebhookTransport.Sent delivery = sent.getFirst();
        String eventId = delivery.headers().get("webhook-id");
        long timestamp = Long.parseLong(delivery.headers().get("webhook-timestamp"));
        assertThat(delivery.headers().get("webhook-signature")).isEqualTo(WebhookSigner.sign(
                created.get("secret").asText(), eventId, timestamp, delivery.body().getBytes(StandardCharsets.UTF_8)));
        assertThat(json.readTree(delivery.body()).at("/data/toStatus").asText()).isEqualTo("contacted");

        String otherKey = keyOf(firm.admin, "webhooks:subscribe", "candidates:read");
        String id = created.get("id").asText();
        expect(get(SUBSCRIPTIONS + "/" + id), otherKey, 404);
        expect(delete(SUBSCRIPTIONS + "/" + id), otherKey, 404);
        assertThat(expect(get(SUBSCRIPTIONS), otherKey, 200).get("subscriptions")).isEmpty();
        assertThat(expect(get("/api/v1/workspace/webhooks"), firm.admin, null, 200))
                .as("an admin's endpoints are a different list").isEmpty();
    }

    @Test
    @DisplayName("a person's key hears the positions they work, and a subscription for one position hears it alone")
    void hearsThePositionsTheOwnerWorks() throws Exception {
        String admin = adminOf(domain);
        String worked = project(admin, "Chief Financial Officer");
        String researcher = seatedResearcher(admin, worked);
        String researchersHost = host();
        expect(post(SUBSCRIPTIONS), keyOf(researcher, "webhooks:subscribe", "projects:read"),
                subscription("https://" + researchersHost + "/in", "position.created"), 201);
        String singleHost = host();
        String workspaceKey = serviceKeyOf(admin, "webhooks:subscribe", "projects:read");
        expect(post(SUBSCRIPTIONS), workspaceKey, """
                {"url":"https://%s/in","events":["position.created"],"positionId":"%s"}"""
                .formatted(singleHost, worked), 201);
        String everyHost = host();
        expect(post(SUBSCRIPTIONS), workspaceKey, subscription("https://" + everyHost + "/in", "position.created"),
                201);

        String notWorked = project(admin, "Head of Retail");
        dispatcher.dispatchDue(Instant.now());

        assertThat(transport.sentTo(researchersHost)).as("a position the researcher is not on").isEmpty();
        assertThat(transport.sentTo(singleHost)).as("not the one position named").isEmpty();
        assertThat(transport.sentTo(everyHost)).hasSize(1);
        assertThat(json.readTree(transport.sentTo(everyHost).getFirst().body()).at("/data/positionId").asText())
                .isEqualTo(notWorked);

        expect(post(SUBSCRIPTIONS), keyOf(researcher, "webhooks:subscribe", "projects:read"), """
                {"url":"https://%s/in","events":["position.created"],"positionId":"%s"}"""
                .formatted(host(), notWorked), 404);
    }

    @Test
    @DisplayName("a revoked key's subscription hears nothing more, and the hourly sweep removes it")
    void goesWithItsKey() throws Exception {
        Firm firm = firm();
        String host = host();
        JsonNode key = body(mvc.perform(post("/api/v1/workspace/api-keys")
                        .header("Authorization", "Bearer " + firm.admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"n8n\",\"kind\":\"PERSONAL\","
                                + "\"scopes\":[\"webhooks:subscribe\",\"candidates:read\"]}"))
                .andExpect(status().isCreated()).andReturn());
        expect(post(SUBSCRIPTIONS), key.get("secret").asText(), subscription("https://" + host + "/in",
                "candidate.status_changed"), 201);

        changeStatus(firm, "contacted");
        mvc.perform(delete("/api/v1/workspace/api-keys/" + key.at("/key/id").asText())
                        .header("Authorization", "Bearer " + firm.admin))
                .andExpect(status().is2xxSuccessful());
        changeStatus(firm, "engaged");
        dispatcher.dispatchDue(Instant.now());

        assertThat(transport.sentTo(host)).as("queued before the revocation, it is not sent after it").isEmpty();
        dispatcher.purge();
        assertThat(db.queryForObject("select count(*) from app_lm_webhook_endpoint where api_key_id = ?::uuid",
                Integer.class, key.at("/key/id").asText())).isZero();
    }

    @Test
    @DisplayName("an address answering 410 Gone is unsubscribed")
    void unsubscribesWhenGone() throws Exception {
        Firm firm = firm();
        String host = host();
        String key = keyOf(firm.admin, "webhooks:subscribe", "candidates:read");
        String id = expect(post(SUBSCRIPTIONS), key, subscription("https://" + host + "/in",
                "candidate.status_changed"), 201).get("id").asText();
        transport.answer(url -> host.equals(url.getHost()) ? 410 : 200);

        changeStatus(firm, "contacted");
        dispatcher.dispatchDue(Instant.now());

        assertThat(transport.sentTo(host)).hasSize(1);
        expect(get(SUBSCRIPTIONS + "/" + id), key, 404);
    }

    @Test
    @DisplayName("a key holds up to 25 subscriptions")
    void capsSubscriptionsPerKey() throws Exception {
        String admin = adminOf(domain);
        JsonNode key = body(mvc.perform(post("/api/v1/workspace/api-keys")
                        .header("Authorization", "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Zapier\",\"kind\":\"PERSONAL\","
                                + "\"scopes\":[\"webhooks:subscribe\",\"projects:read\"]}"))
                .andExpect(status().isCreated()).andReturn());
        String keyId = key.at("/key/id").asText();
        for (int index = 0; index < 25; index++) {
            db.update("""
                    insert into app_lm_webhook_endpoint (workspace_id, url, events, secret_ciphertext, kind, api_key_id)
                    select workspace_id, ?, '["position.created"]'::jsonb, 'sealed', 'KEY', id
                      from app_lm_api_key where id = ?::uuid""", "https://hooks.example.com/" + index, keyId);
        }

        assertThat(expect(post(SUBSCRIPTIONS), key.get("secret").asText(),
                subscription("https://hooks.example.com/26", "position.created"), 409).get("code").asText())
                .isEqualTo("WEBHOOK_SUBSCRIPTION_LIMIT_REACHED");
        expect(post(SUBSCRIPTIONS), keyOf(admin, "webhooks:subscribe", "projects:read"),
                subscription("https://hooks.example.com/other", "position.created"), 201);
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

    private static String host() {
        return "hooks-" + UUID.randomUUID() + ".example.com";
    }

    private static String subscription(String url, String event) {
        return "{\"url\":\"%s\",\"events\":[\"%s\"]}".formatted(url, event);
    }

    private JsonNode expect(MockHttpServletRequestBuilder request, String token, int expected) throws Exception {
        return expect(request, token, null, expected);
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
