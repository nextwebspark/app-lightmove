package app.lightmove.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * The signup-to-workspace plumbing shared by every flow suite: each test works in its own email
 * domain (nothing rolls back — audit writes commit on another thread), and helpers speak real HTTP.
 * Subclasses declare {@code @IntegrationTest} themselves; the recording doubles come with it.
 */
public abstract class FlowTestSupport {

    protected static final String PASSWORD = "secret123";

    /**
     * How long a stream assertion waits. Generous because the work happens on another thread: the
     * LISTEN thread hands an event over and the response fills in shortly after.
     */
    protected static final long STREAM_WAIT_MS = 10_000;

    private static final AtomicInteger RUN = new AtomicInteger();

    @Autowired protected MockMvc mvc;
    @Autowired protected ObjectMapper json;
    @Autowired protected RecordingEmailSender email;
    @Autowired private RecordingProfileEnricher profileEnricher;
    @Autowired private RecordingCompanyEnricher companyEnricher;
    @Autowired private StubGeocoder geocoder;
    @Autowired @FixtureJdbc private JdbcTemplate vendorCache;

    protected String domain;

    @BeforeEach
    void resetNamespace() {
        email.clear();
        // The enrichers are shared with every other suite in the context: an answer one class scripted
        // must not be what the next class's capture comes back with.
        profileEnricher.clear();
        companyEnricher.clear();
        geocoder.clear();
        // The vendor company cache is global by design (V64), so a slug one class's capture
        // remembered would answer the next class's — and its enricher would never be asked.
        vendorCache.update("DELETE FROM app_lm_vendor_company");
        vendorCache.update("DELETE FROM app_lm_vendor_person");
        vendorCache.update("DELETE FROM app_lm_vendor_people_search");
        domain = "firm%d-%s.example".formatted(RUN.incrementAndGet(),
                getClass().getSimpleName().toLowerCase());
    }

    protected JsonNode signup(String name, String emailAddress) throws Exception {
        return body(mvc.perform(post("/api/v1/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"%s","email":"%s","password":"%s","termsAccepted":true}
                                """.formatted(name, emailAddress, PASSWORD)))
                .andReturn());
    }

    /**
     * Signs up, clicks the emailed link, and returns the bearer token that redeeming it minted — no
     * second login, because verifying is one.
     */
    protected String verifiedUser(String name, String emailAddress) throws Exception {
        signup(name, emailAddress);
        MvcResult verified = mvc.perform(post("/api/v1/auth/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(java.util.Map.of("token", email.latestTokenFor(emailAddress)))))
                .andExpect(status().isOk())
                .andReturn();
        return body(verified).get("accessToken").asText();
    }

    protected String login(String emailAddress) throws Exception {
        JsonNode body = body(mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s"}
                                """.formatted(emailAddress, PASSWORD)))
                .andReturn());
        assertThat(body.get("accessToken")).as("login for %s failed: %s", emailAddress, body).isNotNull();
        return body.get("accessToken").asText();
    }

    /** @return the new workspace's id. The caller's token stays stale; re-login for tenant claims. */
    protected String createWorkspace(String bearerToken, String name) throws Exception {
        return createWorkspace(bearerToken, name, "COMPANY");
    }

    protected String createWorkspace(String bearerToken, String name, String mode) throws Exception {
        MvcResult result = mvc.perform(post("/api/v1/onboarding/workspace")
                        .header("Authorization", "Bearer " + bearerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"mode":"%s","name":"%s"}
                                """.formatted(mode, name)))
                .andExpect(status().isCreated())
                .andReturn();
        return body(result).at("/workspace/id").asText();
    }

    /** Turns on both of #922's AI switches — for a test about what the AI does, whatever the workspace's defaults. */
    protected void switchOnPeopleAi(String workspaceId) {
        vendorCache.update("""
                UPDATE app_lm_workspace SET ai_draft_assessments = true, ai_enrich_automatically = true
                WHERE id = ?::uuid
                """, workspaceId);
    }

    /** Turns off both of #922's AI switches, as an admin would in Settings. */
    protected void switchOffPeopleAi(String workspaceId) {
        vendorCache.update("""
                UPDATE app_lm_workspace SET ai_draft_assessments = false, ai_enrich_automatically = false
                WHERE id = ?::uuid
                """, workspaceId);
    }

    /** Admin invites, invitee signs up verified and accepts — the fast path to a second member. */
    protected void inviteAndAccept(String adminToken, String name, String inviteeEmail, String role)
            throws Exception {
        mvc.perform(post("/api/v1/invitations")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                [{"email":"%s","role":"%s"}]
                                """.formatted(inviteeEmail, role)))
                .andExpect(status().isOk());

        String token = email.latestTokenFor(inviteeEmail);
        String invitee = verifiedUser(name, inviteeEmail);
        mvc.perform(post("/api/v1/onboarding/invitations/accept")
                        .header("Authorization", "Bearer " + invitee)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"%s"}
                                """.formatted(token)))
                .andExpect(status().isOk());
    }

    /**
     * A pure client: a representative named on a client record, signed up from the invitation, holding the
     * workspace {@code CLIENT} role alone. @return their bearer token
     */
    protected String clientRepresentative(String adminToken, String fullName, String representativeEmail)
            throws Exception {
        String clientId = body(mvc.perform(post("/api/v1/clients")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"customName":"%s Holdings"}
                                """.formatted(fullName)))
                .andExpect(status().isCreated())
                .andReturn()).get("id").asText();
        mvc.perform(post("/api/v1/clients/" + clientId + "/representatives")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"%s","position":"Sponsor","email":"%s"}
                                """.formatted(fullName, representativeEmail)))
                .andExpect(status().isCreated());
        return body(mvc.perform(post("/api/v1/onboarding/accept-invitation-signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"%s","fullName":"%s","password":"%s","termsAccepted":true}
                                """.formatted(email.latestTokenFor(representativeEmail), fullName, PASSWORD)))
                .andExpect(status().isCreated())
                .andReturn()).get("accessToken").asText();
    }

    /** The member id of the given email on the roster, read as the given caller. */
    protected String memberIdOf(String callerToken, String memberEmail) throws Exception {
        JsonNode roster = body(mvc.perform(get("/api/v1/members")
                        .header("Authorization", "Bearer " + callerToken))
                .andExpect(status().isOk())
                .andReturn());
        for (JsonNode member : roster) {
            if (member.get("email").asText().equals(memberEmail)) {
                return member.get("memberId").asText();
            }
        }
        throw new AssertionError(memberEmail + " not on the roster: " + roster);
    }

    /** The id of the caller's workspace's exit reason of this key, for a status that asks why someone left. */
    protected String exitReasonId(String callerToken, String reasonKey) throws Exception {
        JsonNode catalog = body(mvc.perform(get("/api/v1/workspace/pipeline/reasons")
                        .header("Authorization", "Bearer " + callerToken))
                .andExpect(status().isOk())
                .andReturn());
        for (JsonNode reason : catalog.get("reasons")) {
            if (reason.get("key").asText().equals(reasonKey)) {
                return reason.get("id").asText();
            }
        }
        throw new AssertionError("no exit reason " + reasonKey + " in " + catalog);
    }

    protected JsonNode body(MvcResult result) throws Exception {
        return json.readTree(result.getResponse().getContentAsString());
    }

    protected String codeOf(MvcResult result) throws Exception {
        JsonNode node = body(result).get("code");
        return node == null ? null : node.asText();
    }

    /**
     * Opens an SSE stream and hands back the in-flight result.
     *
     * <p>{@code request().asyncStarted()} is what makes an SSE test possible at all: MockMvc begins
     * async processing and returns the {@code MvcResult} while the emitter stays open, and
     * {@code MockHttpServletResponse} accumulates bytes as they are written to it from whichever
     * thread is writing. Assert on it with {@link #awaitContent}.
     */
    protected MvcResult openStream(String url, String bearerToken) throws Exception {
        return mvc.perform(get(url).header("Authorization", "Bearer " + bearerToken))
                .andExpect(request().asyncStarted())
                .andReturn();
    }

    /**
     * Waits for a stream to contain something, then asserts it.
     *
     * <p>{@code untilAsserted} rather than {@code until}, so a timeout fails on the assertion and the
     * message shows what the stream <i>did</i> say — the difference between a debuggable failure and
     * "condition was not fulfilled".
     */
    protected void awaitContent(MvcResult stream, String expected) {
        Awaitility.await()
                .atMost(Duration.ofMillis(STREAM_WAIT_MS))
                .pollInterval(Duration.ofMillis(100))
                .untilAsserted(() ->
                        assertThat(stream.getResponse().getContentAsString()).contains(expected));
    }
}
