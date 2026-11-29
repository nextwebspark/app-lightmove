package app.lightmove.api.candidate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.lightmove.api.FlowTestSupport;
import app.lightmove.api.IntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import tools.jackson.databind.JsonNode;

/**
 * Background — local-national status, citizenship and gender — is the team's record (#1468): read and written on its
 * own staff-only route, never on the row a client seat reads, and saved only over the version it was opened with.
 */
@IntegrationTest
class PersonBackgroundIntegrationTest extends FlowTestSupport {

    private String admin;

    @Test
    @DisplayName("staff record background on its own route; the candidate read and the profile save never carry it")
    void backgroundHasItsOwnDoor() throws Exception {
        String cfo = firmWithMandate("Background Firm");
        mvc.perform(post("/api/v1/projects/" + cfo + "/candidates")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Fatima Al Mazrouei","nationality":"Emirati","gender":"female"}"""))
                .andExpect(status().isBadRequest());
        JsonNode filed = add(cfo, """
                {"fullName":"Fatima Al Mazrouei"}""");
        String candidateId = filed.get("id").asText();
        assertThat(filed.has("nationality")).isFalse();
        assertThat(filed.has("gender")).isFalse();

        JsonNode opened = background(admin, cfo, candidateId);
        assertThat(opened.get("localNational").isNull()).isTrue();
        assertThat(opened.get("nationality").isNull()).isTrue();
        assertThat(opened.get("gender").isNull()).isTrue();

        JsonNode saved = body(mvc.perform(put(backgroundUrl(cfo, candidateId))
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"localNational":"uae_national","nationality":"AE","gender":"female","version":%d}"""
                                .formatted(opened.get("version").asLong())))
                .andExpect(status().isOk())
                .andReturn());
        assertThat(saved.get("localNational").asText()).isEqualTo("uae_national");
        assertThat(saved.get("nationality").asText()).isEqualTo("AE");
        assertThat(saved.get("gender").asText()).isEqualTo("female");
        assertThat(saved.get("version").asLong()).isGreaterThan(opened.get("version").asLong());

        String read = mvc.perform(get("/api/v1/projects/" + cfo + "/candidates/" + candidateId)
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(read).doesNotContain("uae_national", "\"AE\"", "female");

        JsonNode pool = body(mvc.perform(get("/api/v1/candidates/" + filed.get("personId").asText())
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andReturn());
        assertThat(pool.get("localNational").asText()).as("the staff-only pool drawer reads it")
                .isEqualTo("uae_national");
        assertThat(pool.get("nationality").asText()).isEqualTo("AE");

        JsonNode line = body(mvc.perform(get("/api/v1/projects/" + cfo + "/candidates/" + candidateId + "/timeline")
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andReturn()).get("entries").get(0);
        assertThat(line.get("kind").asText()).isEqualTo("PROFILE_EDITED");
        assertThat(line.toString()).contains("UAE national", "United Arab Emirates");
    }

    @Test
    @DisplayName("a save over a version someone else moved on is refused, and so is a country that does not exist")
    void staleAndUnknownAreRefused() throws Exception {
        String cfo = firmWithMandate("Stale Background Firm");
        String candidateId = add(cfo, """
                {"fullName":"Omar Farouk"}""").get("id").asText();
        long opened = background(admin, cfo, candidateId).get("version").asLong();

        save(cfo, candidateId, """
                {"localNational":"not_local_national","nationality":"EG","version":%d}""".formatted(opened), 200);
        String stale = codeOf(save(cfo, candidateId, """
                {"localNational":"ksa_national","version":%d}""".formatted(opened), 409));
        assertThat(stale).isEqualTo("PERSON_BACKGROUND_STALE");

        long current = background(admin, cfo, candidateId).get("version").asLong();
        assertThat(codeOf(save(cfo, candidateId, """
                {"nationality":"XX","version":%d}""".formatted(current), 400))).isEqualTo("VALIDATION_FAILED");
        assertThat(codeOf(save(cfo, candidateId, """
                {"nationality":"Egyptian","version":%d}""".formatted(current), 400))).isEqualTo("VALIDATION_FAILED");
        assertThat(codeOf(save(cfo, candidateId, """
                {"localNational":"emirati","version":%d}""".formatted(current), 400))).isEqualTo("VALIDATION_FAILED");
        assertThat(background(admin, cfo, candidateId).get("nationality").asText()).isEqualTo("EG");
    }

    @Test
    @DisplayName("a client seat on the position reaches neither half of the route")
    void aClientSeatReachesNone() throws Exception {
        String cfo = firmWithMandate("Client Background Firm");
        String candidateId = add(cfo, """
                {"fullName":"Lina Said"}""").get("id").asText();
        String client = clientOn(cfo);

        mvc.perform(get(backgroundUrl(cfo, candidateId)).header("Authorization", "Bearer " + client))
                .andExpect(status().isForbidden());
        mvc.perform(put(backgroundUrl(cfo, candidateId))
                        .header("Authorization", "Bearer " + client)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"gender":"female","version":0}"""))
                .andExpect(status().isForbidden());
    }

    // ── fixture ──────────────────────────────────────────────────────────────

    private String firmWithMandate(String name) throws Exception {
        String address = "alok@" + domain;
        createWorkspace(verifiedUser("Alok Kumar", address), name);
        admin = login(address);
        String clientId = body(mvc.perform(post("/api/v1/clients")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"customName":"Group Finance"}"""))
                .andReturn()).get("id").asText();
        return body(mvc.perform(post("/api/v1/projects")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"clientId":"%s","positionTitle":"Chief Financial Officer"}""".formatted(clientId)))
                .andExpect(status().isCreated())
                .andReturn()).get("id").asText();
    }

    private String clientOn(String projectId) throws Exception {
        String clientEmail = "client@background-client-" + domain;
        mvc.perform(post("/api/v1/projects/" + projectId + "/representatives/invitations")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"A Client","position":"Chair","email":"%s"}
                                """.formatted(clientEmail)))
                .andExpect(status().isOk());
        return body(mvc.perform(post("/api/v1/onboarding/accept-invitation-signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"%s","fullName":"A Client","password":"%s","termsAccepted":true}
                                """.formatted(email.latestTokenFor(clientEmail), PASSWORD)))
                .andExpect(status().isCreated())
                .andReturn()).get("accessToken").asText();
    }

    private JsonNode add(String projectId, String json) throws Exception {
        return body(mvc.perform(post("/api/v1/projects/" + projectId + "/candidates")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isCreated())
                .andReturn());
    }

    private JsonNode background(String token, String projectId, String candidateId) throws Exception {
        return body(mvc.perform(get(backgroundUrl(projectId, candidateId)).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn());
    }

    private org.springframework.test.web.servlet.MvcResult save(String projectId, String candidateId, String json,
                                                                int expected) throws Exception {
        return mvc.perform(put(backgroundUrl(projectId, candidateId))
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().is(expected))
                .andReturn();
    }

    private static String backgroundUrl(String projectId, String candidateId) {
        return "/api/v1/projects/" + projectId + "/candidates/" + candidateId + "/background";
    }
}
