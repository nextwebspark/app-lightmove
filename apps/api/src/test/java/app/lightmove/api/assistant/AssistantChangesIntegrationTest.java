package app.lightmove.api.assistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.lightmove.api.FixtureJdbc;
import app.lightmove.api.FlowTestSupport;
import app.lightmove.api.IntegrationTest;
import app.lightmove.api.StubChatModel;
import java.time.Duration;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;

/**
 * The assistant proposing a change: the model's tool changes nothing and stores the proposal on its turn; the person
 * confirms it, once, and it runs as them through the capability the public API and MCP use, so the same gate decides.
 */
@IntegrationTest
class AssistantChangesIntegrationTest extends FlowTestSupport {

    private static final String AGENT_MARKER = "load the skill that matches the question";
    private static final Pattern COMPLETE_DONE_EVENT = Pattern.compile("event:done\\ndata:(.+)\\n\\n");

    @Autowired @FixtureJdbc JdbcTemplate db;
    @Autowired StubChatModel model;

    @BeforeEach
    @AfterEach
    void resetModel() {
        model.reset();
    }

    @Test
    @DisplayName("a proposed status changes nothing until confirmed, then lands as the person's change, once")
    void proposedThenConfirmed() throws Exception {
        String admin = adminOf(domain);
        String projectId = project(admin);
        String candidateId = map(admin, projectId, capture(admin, projectId, "ACWA Power"), "Layla Haddad");
        model.callToolWhenSystemContains(AGENT_MARKER, "proposeExecutiveStatus",
                "{\"candidateId\":\"" + candidateId + "\",\"status\":\"contacted\"}");

        JsonNode turn = askAndAwait(admin, projectId, "Mark Layla as contacted");
        assertThat(turn.at("/proposedChanges/0/capability").asText()).isEqualTo("candidates.change_status");
        assertThat(turn.at("/proposedChanges/0/summary").asText()).as("the workspace's own name for the status")
                .isEqualTo("Change Layla Haddad's status to Awaiting reply");
        assertThat(turn.get("changesApplied").isNull()).isTrue();
        assertThat(statusOf(admin, projectId, candidateId)).as("a proposal changes nothing").isEqualTo("identified");

        String turnId = turn.get("id").asText();
        JsonNode outcome = confirm(admin, turnId, "{\"changes\":[{\"index\":0}]}", 200);
        assertThat(outcome.at("/results/0/applied").asBoolean()).isTrue();
        assertThat(outcome.get("complete").asBoolean()).isTrue();
        assertThat(statusOf(admin, projectId, candidateId)).isEqualTo("contacted");
        assertThat(db.queryForObject("""
                select count(*) from app_lm_audit_event
                where event_type = 'CAPABILITY_CALL' and metadata->>'via' = 'ASSISTANT'
                  and metadata->>'credentialId' = ? and outcome = 'SUCCESS'""", Integer.class, turnId)).isEqualTo(1);

        assertThat(confirm(admin, turnId, "{\"changes\":[{\"index\":0}]}", 409).get("code").asText())
                .isEqualTo("ASSISTANT_CHANGES_ALREADY_CONFIRMED");
        JsonNode thread = body(mvc.perform(get("/api/v1/assistant/threads/" + turn.get("threadId").asText())
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk()).andReturn());
        assertThat(thread.at("/turns/0/changesApplied/results/0/applied").asBoolean()).isTrue();
    }

    @Test
    @DisplayName("only the turn's own person confirms, only changes it proposed, and the gate re-checks each one")
    void confirmationIsHeldToTheTurn() throws Exception {
        String admin = adminOf(domain);
        String projectId = project(admin);
        String candidateId = map(admin, projectId, capture(admin, projectId, "ACWA Power"), "Layla Haddad");
        model.callToolWhenSystemContains(AGENT_MARKER, "proposeExecutiveStage",
                "{\"candidateId\":\"" + candidateId + "\",\"stage\":\"declined\"}");
        String turnId = askAndAwait(admin, projectId, "Decline Layla").get("id").asText();

        inviteAndAccept(admin, "Sara Al-Mansour", "sara@" + domain, "MEMBER");
        String sara = login("sara@" + domain);
        confirm(sara, turnId, "{\"changes\":[{\"index\":0}]}", 404);
        assertThat(confirm(admin, turnId, "{\"changes\":[{\"index\":3}]}", 400).get("code").asText())
                .isEqualTo("VALIDATION_FAILED");

        mvc.perform(delete("/api/v1/projects/" + projectId + "/candidates/" + candidateId)
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isNoContent());
        JsonNode outcome = confirm(admin, turnId, "{\"changes\":[{\"index\":0}]}", 200);
        assertThat(outcome.at("/results/0/applied").asBoolean()).isFalse();
        assertThat(outcome.at("/results/0/refusedCode").asText()).isEqualTo("NOT_FOUND");
    }

    @Test
    @DisplayName("an executive the mandate never mapped is not proposed, and the model is told why")
    void unknownTargetIsNotProposed() throws Exception {
        String admin = adminOf(domain);
        String projectId = project(admin);
        model.callToolWhenSystemContains(AGENT_MARKER, "proposeExecutiveStatus",
                "{\"candidateId\":\"" + UUID.randomUUID() + "\",\"status\":\"contacted\"}");

        JsonNode turn = askAndAwait(admin, projectId, "Mark them contacted");
        assertThat(turn.get("proposedChanges").isEmpty()).isTrue();
        assertThat(model.prompts().getLast().getInstructions().toString())
                .contains("This mandate has mapped no executive");
    }

    @Test
    @DisplayName("what the assistant may not do is a link under its answer, built by the server, never by the model")
    void handsOffWhatItMayNotDo() throws Exception {
        String admin = adminOf(domain);
        String projectId = project(admin);
        String candidateId = map(admin, projectId, capture(admin, projectId, "ACWA Power"), "Layla Haddad");
        model.callToolWhenSystemContains(AGENT_MARKER, "linkToScreen",
                "{\"action\":\"send_email\",\"candidateId\":\"" + candidateId + "\"}");

        JsonNode turn = askAndAwait(admin, projectId, "Email Layla to set up a first call");
        assertThat(turn.at("/handoffs/0/action").asText()).isEqualTo("send_email");
        assertThat(turn.at("/handoffs/0/url").asText())
                .endsWith("/projects/" + projectId + "/pipeline?candidate=" + candidateId + "&section=outreach");
        assertThat(turn.get("proposedChanges").isEmpty()).as("a link changes nothing").isTrue();
    }

    private JsonNode confirm(String token, String turnId, String json, int expected) throws Exception {
        MvcResult answered = mvc.perform(post("/api/v1/assistant/turns/" + turnId + "/changes")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(json))
                .andReturn();
        assertThat(answered.getResponse().getStatus()).as(answered.getResponse().getContentAsString())
                .isEqualTo(expected);
        return body(answered);
    }

    private String statusOf(String token, String projectId, String candidateId) throws Exception {
        return body(mvc.perform(get("/api/v1/projects/" + projectId + "/candidates/" + candidateId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn()).get("status").asText();
    }

    private JsonNode askAndAwait(String token, String projectId, String question) throws Exception {
        MvcResult stream = mvc.perform(post("/api/v1/projects/" + projectId + "/assistant/ask")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"" + question + "\"}"))
                .andExpect(request().asyncStarted())
                .andReturn();
        String data = Awaitility.await()
                .atMost(Duration.ofMillis(STREAM_WAIT_MS))
                .pollInterval(Duration.ofMillis(50))
                .until(() -> COMPLETE_DONE_EVENT.matcher(stream.getResponse().getContentAsString()), Matcher::find)
                .group(1);
        return json.readTree(data);
    }

    private String adminOf(String emailDomain) throws Exception {
        String alok = "alok@" + emailDomain;
        createWorkspace(verifiedUser("Alok Kumar", alok), "Assistant Changes Firm");
        return login(alok);
    }

    private String project(String admin) throws Exception {
        String clientId = body(mvc.perform(post("/api/v1/clients")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customName\":\"Client " + UUID.randomUUID() + "\"}"))
                .andExpect(status().isCreated()).andReturn()).get("id").asText();
        return body(mvc.perform(post("/api/v1/projects")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientId\":\"" + clientId + "\",\"positionTitle\":\"Group CFO\"}"))
                .andExpect(status().isCreated()).andReturn()).get("id").asText();
    }

    private String capture(String admin, String projectId, String companyName) throws Exception {
        return body(mvc.perform(post("/api/v1/projects/" + projectId + "/triage/capture")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"companyName\":\"" + companyName + "\"}"))
                .andExpect(status().isCreated()).andReturn()).get("id").asText();
    }

    private String map(String admin, String projectId, String companyId, String fullName) throws Exception {
        return body(mvc.perform(post("/api/v1/projects/" + projectId + "/candidates")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"triageCompanyId\":\"" + companyId + "\",\"fullName\":\"" + fullName + "\"}"))
                .andExpect(status().isCreated()).andReturn()).get("id").asText();
    }
}
