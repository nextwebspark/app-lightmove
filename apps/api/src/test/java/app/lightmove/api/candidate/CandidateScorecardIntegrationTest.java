package app.lightmove.api.candidate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.lightmove.api.FixtureJdbc;
import app.lightmove.api.FlowTestSupport;
import app.lightmove.api.IntegrationTest;
import app.lightmove.api.StubChatModel;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;

/**
 * A consultant's assessment of an executive (V135): scored against the brief as it stands, kept through a
 * rename of the brief, refused when stale, a draft again after any change to a reviewed one, and never read or
 * written by a client seat.
 */
@IntegrationTest
class CandidateScorecardIntegrationTest extends FlowTestSupport {

    private String admin;

    @Test
    @DisplayName("scores are tallied against the brief, and survive a rename of the criterion as retired")
    void scoresFollowTheBrief() throws Exception {
        firm("Scorecard Firm");
        String cfo = mandate("Chief Financial Officer");
        competencies(cfo, """
                {"technical":[{"name":"Treasury","weight":60},{"name":"Reporting","weight":40}],
                 "behavioural":[{"name":"Leadership","weight":100}],"technicalShare":60}""");
        String candidateId = add(cfo, "Fatima Al Mazrouei");

        JsonNode blank = read(admin, cfo, candidateId);
        assertThat(blank.get("version").isNull()).isTrue();
        assertThat(blank.get("status").asText()).isEqualTo("draft");
        assertThat(blank.get("criteriaCount").asInt()).isEqualTo(3);
        assertThat(blank.get("scoredCount").asInt()).isZero();

        JsonNode saved = save(admin, cfo, candidateId, """
                {"version":null,"markReviewed":false,
                 "scores":[{"panel":"technical","name":"treasury","score":10,"evidence":"Ran group treasury"},
                           {"panel":"behavioural","name":"Leadership","score":5}],
                 "report":{"careerSummary":"Twenty years in GCC finance."}}""");
        assertThat(saved.get("overall").asDouble()).isEqualTo(56.0);
        assertThat(saved.get("panels").get(0).get("criteria").get(0).get("name").asText()).isEqualTo("Treasury");
        assertThat(saved.get("report").get("careerSummary").asText()).isEqualTo("Twenty years in GCC finance.");
        assertThat(saved.get("updatedByName").asText()).isEqualTo("Alok Kumar");

        competencies(cfo, """
                {"technical":[{"name":"Group Treasury","weight":60},{"name":"Reporting","weight":40}],
                 "behavioural":[{"name":"Leadership","weight":100}]}""");

        JsonNode afterRename = read(admin, cfo, candidateId);
        assertThat(afterRename.get("retired").get(0).get("name").asText()).isEqualTo("Treasury");
        assertThat(afterRename.get("retired").get(0).get("score").asInt()).isEqualTo(10);
        assertThat(afterRename.get("overall").asDouble()).isEqualTo(20.0);
    }

    @Test
    @DisplayName("what a score rests on and whether it lacks evidence are the server's: a save naming either is "
            + "refused")
    void aSaveCannotForgeSources() throws Exception {
        firm("Sources Firm");
        String cfo = mandate("Chief Financial Officer");
        competencies(cfo, """
                {"technical":[{"name":"Treasury","weight":100}],
                 "behavioural":[{"name":"Leadership","weight":100}],"technicalShare":60}""");
        String candidateId = add(cfo, "Mariam Al Suwaidi");

        for (String forged : List.of(
                """
                {"version":null,"markReviewed":false,"report":{},
                 "scores":[{"panel":"technical","name":"Treasury","score":8,
                            "sources":[{"kind":"note","label":"Note · Someone"}]}]}""",
                """
                {"version":null,"markReviewed":false,"report":{},
                 "scores":[{"panel":"behavioural","name":"Leadership","score":null,"insufficientEvidence":true}]}""",
                """
                {"version":null,"markReviewed":false,"scores":[],
                 "report":{"careerSummary":"Twenty years.","evidence":[{"section":"CAREER_SUMMARY"}]}}""")) {
            String refused = codeOf(mvc.perform(put(url(cfo, candidateId))
                            .header("Authorization", "Bearer " + admin)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(forged))
                    .andExpect(status().isBadRequest())
                    .andReturn());
            assertThat(refused).isEqualTo("VALIDATION_FAILED");
        }

        JsonNode saved = save(admin, cfo, candidateId, """
                {"version":null,"markReviewed":false,
                 "scores":[{"panel":"technical","name":"Treasury","score":8,"evidence":"Ran treasury"}],
                 "report":{"careerSummary":"Twenty years."}}""");
        JsonNode treasury = saved.get("panels").get(0).get("criteria").get(0);
        assertThat(treasury.get("sources")).isEmpty();
        assertThat(treasury.get("insufficientEvidence").asBoolean()).isFalse();
        assertThat(saved.get("reportEvidence").isEmpty()).isTrue();
    }

    @Test
    @DisplayName("a stale save is refused, and changing a reviewed assessment makes it a draft again")
    void staleSavesAreRefusedAndReviewIsUndoneByAnyChange() throws Exception {
        firm("Review Firm");
        String cfo = mandate("Chief Financial Officer");
        String candidateId = add(cfo, "Khalid Al Harbi");

        JsonNode reviewed = save(admin, cfo, candidateId, """
                {"version":null,"markReviewed":true,"scores":[],"report":{"concerns":"Notice period"}}""");
        assertThat(reviewed.get("status").asText()).isEqualTo("reviewed");
        assertThat(reviewed.get("reviewedByName").asText()).isEqualTo("Alok Kumar");
        long version = reviewed.get("version").asLong();

        String stale = codeOf(mvc.perform(put(url(cfo, candidateId))
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"version":null,"markReviewed":false,"scores":[],"report":{}}"""))
                .andExpect(status().isConflict())
                .andReturn());
        assertThat(stale).isEqualTo("CANDIDATE_ASSESSMENT_STALE");

        JsonNode redrafted = save(admin, cfo, candidateId, """
                {"version":%d,"markReviewed":false,"scores":[],"report":{"concerns":"Six months' notice"}}"""
                .formatted(version));
        assertThat(redrafted.get("status").asText()).isEqualTo("draft");
        assertThat(redrafted.get("reviewedAt").isNull()).isTrue();

        JsonNode timeline = body(mvc.perform(get("/api/v1/projects/" + cfo + "/candidates/" + candidateId
                        + "/timeline").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andReturn());
        assertThat(timeline.get("entries").findValuesAsString("kind")).contains("ASSESSMENT_REVIEWED");
    }

    @Test
    @DisplayName("a score outside 0–10 is a 400, and a client seat neither reads nor writes an assessment")
    void outOfRangeAndClientSeatsAreRefused() throws Exception {
        firm("Refusal Firm");
        String cfo = mandate("Chief Financial Officer");
        String candidateId = add(cfo, "Hamad Al Suwaidi");

        mvc.perform(put(url(cfo, candidateId))
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"version":null,"markReviewed":false,
                                 "scores":[{"panel":"technical","name":"Anything","score":11}],"report":{}}"""))
                .andExpect(status().isBadRequest());

        String client = clientOn(cfo);
        mvc.perform(get(url(cfo, candidateId)).header("Authorization", "Bearer " + client))
                .andExpect(status().isForbidden());
        mvc.perform(put(url(cfo, candidateId))
                        .header("Authorization", "Bearer " + client)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"version":null,"markReviewed":false,"scores":[],"report":{}}"""))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("each AI draft is confirmed, changed or cleared on its own, submit waits for all of them, the log "
            + "names who decided, and a client seat learns only that the report was AI-assisted")
    void everyAiDraftIsConfirmedByAPerson() throws Exception {
        firm("Confirm Firm");
        String cfo = mandate("Chief Financial Officer");
        competencies(cfo, """
                {"technical":[{"name":"Treasury","weight":60},{"name":"Reporting","weight":40}],
                 "behavioural":[{"name":"Leadership","weight":100}],"technicalShare":60}""");
        String candidateId = add(cfo, "Noura Al Kaabi");
        String client = clientOn(cfo);
        assertThat(report(client, cfo).get("aiAssisted").asBoolean()).isFalse();

        model.answerWhenSystemContains(DRAFTING_PROMPT, AI_DRAFT);
        JsonNode drafted;
        try {
            drafted = body(mvc.perform(post(url(cfo, candidateId) + "/ai").header("Authorization", "Bearer " + admin))
                    .andExpect(status().isOk())
                    .andReturn());
        } finally {
            model.reset();
        }
        JsonNode treasury = drafted.get("panels").get(0).get("criteria").get(0);
        assertThat(treasury.get("aiDrafted").asBoolean()).isTrue();
        String treasuryKey = treasury.get("key").asText();
        assertThat(treasuryKey).isEqualTo("TECHNICAL:treasury");

        String unconfirmed = codeOf(mvc.perform(put(url(cfo, candidateId))
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(untouched(drafted)))
                .andExpect(status().isConflict())
                .andReturn());
        assertThat(unconfirmed).isEqualTo("ASSESSMENT_UNCONFIRMED_SCORES");

        JsonNode confirmed = confirm(cfo, candidateId, drafted.get("version").asLong(), treasuryKey);
        JsonNode keptTreasury = confirmed.get("panels").get(0).get("criteria").get(0);
        assertThat(keptTreasury.get("aiDrafted").asBoolean()).isFalse();
        assertThat(keptTreasury.get("score").asInt()).isEqualTo(8);
        assertThat(keptTreasury.get("sources")).as("a confirmed value keeps what it rests on").hasSize(1);

        String again = codeOf(mvc.perform(post(url(cfo, candidateId) + "/confirm")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"version":%d,"key":"%s"}""".formatted(confirmed.get("version").asLong(), treasuryKey)))
                .andExpect(status().isConflict())
                .andReturn());
        assertThat(again).isEqualTo("ASSESSMENT_DRAFT_ALREADY_DECIDED");
        String stale = codeOf(mvc.perform(post(url(cfo, candidateId) + "/confirm")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"version":%d,"key":"report:careerSummary"}""".formatted(drafted.get("version").asLong())))
                .andExpect(status().isConflict())
                .andReturn());
        assertThat(stale).isEqualTo("CANDIDATE_ASSESSMENT_STALE");

        JsonNode careerKept = confirm(cfo, candidateId, confirmed.get("version").asLong(), "report:careerSummary");
        JsonNode reviewed = save(admin, cfo, candidateId, """
                {"version":%d,"markReviewed":true,
                 "scores":[{"panel":"technical","name":"Treasury","score":8,"evidence":"Ran group treasury."},
                           {"panel":"technical","name":"Reporting","score":7,"evidence":"Built the reporting function."}],
                 "report":{"careerSummary":"A GCC finance leader."}}""".formatted(careerKept.get("version").asLong()));
        assertThat(reviewed.get("status").asText()).isEqualTo("reviewed");
        assertThat(reviewed.get("overall").asInt()).as("29 of 36 and 17 of 24").isEqualTo(46);

        JsonNode log = body(mvc.perform(get(url(cfo, candidateId) + "/ai-decisions")
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andReturn());
        assertThat(log).hasSize(4);
        assertThat(log.findValuesAsString("decidedByName")).containsOnly("Alok Kumar");
        assertThat(log.get(log.size() - 1).get("key").asText()).as("newest first").isEqualTo(treasuryKey);
        assertThat(log).anySatisfy(line -> {
            assertThat(line.get("criterion").asText()).isEqualTo("Reporting");
            assertThat(line.get("panel").asText()).isEqualTo("technical");
            assertThat(line.get("outcome").asText()).isEqualTo("changed");
            assertThat(line.get("aiScore").asInt()).isEqualTo(6);
            assertThat(line.get("finalScore").asInt()).isEqualTo(7);
        });
        assertThat(log).anySatisfy(line -> {
            assertThat(line.get("section").asText()).isEqualTo("concerns");
            assertThat(line.get("outcome").asText()).isEqualTo("cleared");
        });
        assertThat(log).filteredOn(line -> line.get("outcome").asText().equals("kept")).hasSize(2);
        String stored = db.queryForObject("""
                SELECT string_agg(coalesce(ai_text, '') || coalesce(final_text, ''), ' ')
                FROM app_lm_candidate_assessment_ai_decision WHERE candidate_id = ?::uuid""", String.class, candidateId);
        assertThat(stored).as("the log keeps the candidate's evidence, never a colleague's name")
                .contains("Probe the reporting.").doesNotContain("Alok Kumar");

        mvc.perform(get(url(cfo, candidateId) + "/ai-decisions").header("Authorization", "Bearer " + client))
                .andExpect(status().isForbidden());
        mvc.perform(post(url(cfo, candidateId) + "/confirm")
                        .header("Authorization", "Bearer " + client)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"version":0,"key":"report:coreValue"}"""))
                .andExpect(status().isForbidden());
        String clientReport = mvc.perform(get("/api/v1/projects/" + cfo + "/report")
                        .header("Authorization", "Bearer " + client))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(json.readTree(clientReport).get("aiAssisted").asBoolean()).isTrue();
        assertThat(clientReport).doesNotContain("Ran group treasury", "Probe the reporting", "A GCC finance leader",
                "\"overall\"", "aiDrafted", "Alok Kumar");

        note(cfo, candidateId, "Called her: she rebuilt the reporting function herself.");
        model.answerWhenSystemContains(DRAFTING_PROMPT, AI_DRAFT);
        JsonNode redrafted;
        try {
            redrafted = body(mvc.perform(post(url(cfo, candidateId) + "/ai").header("Authorization", "Bearer " + admin))
                    .andExpect(status().isOk())
                    .andReturn());
        } finally {
            model.reset();
        }
        assertThat(redrafted.get("report").toString()).as("a section a person cleared stays theirs")
                .doesNotContain("Probe the reporting");
        assertThat(redrafted.get("reportAiDrafted")).isEmpty();
    }

    @Test
    @DisplayName("a save and a confirm are announced on the position's stream, so a colleague's open drawer rereads it")
    void aSaveAndAConfirmAreAnnounced() throws Exception {
        firm("Announce Firm");
        String cfo = mandate("Chief Financial Officer");
        competencies(cfo, """
                {"technical":[{"name":"Treasury","weight":100}],
                 "behavioural":[{"name":"Leadership","weight":100}],"technicalShare":60}""");
        String candidateId = add(cfo, "Noura Al Kaabi");
        MvcResult stream = openStream("/api/v1/projects/" + cfo + "/stream", admin);
        awaitContent(stream, "event:connected");

        JsonNode saved = save(admin, cfo, candidateId, """
                {"version":null,"markReviewed":false,
                 "scores":[{"panel":"technical","name":"Treasury","score":8}],"report":{}}""");
        awaitAnnouncements(stream, 1);

        db.update("UPDATE app_lm_candidate_scorecard SET ai_drafted = ?::jsonb WHERE candidate_id = ?::uuid",
                "[\"TECHNICAL:treasury\"]", candidateId);
        confirm(cfo, candidateId, saved.get("version").asLong(), "TECHNICAL:treasury");
        awaitAnnouncements(stream, 2);
    }

    @Test
    @DisplayName("one save decides every AI draft, keeping the ones it names, and submitting again changes nothing")
    void aReviewIsOneSaveAndAResubmitIsANoOp() throws Exception {
        firm("Review Dialog Firm");
        String cfo = mandate("Chief Financial Officer");
        competencies(cfo, """
                {"technical":[{"name":"Treasury","weight":60},{"name":"Reporting","weight":40}],
                 "behavioural":[{"name":"Leadership","weight":100}],"technicalShare":60}""");
        String candidateId = add(cfo, "Mariam Al Nuaimi");

        model.answerWhenSystemContains(DRAFTING_PROMPT, AI_DRAFT);
        JsonNode drafted;
        try {
            drafted = body(mvc.perform(post(url(cfo, candidateId) + "/ai").header("Authorization", "Bearer " + admin))
                    .andExpect(status().isOk())
                    .andReturn());
        } finally {
            model.reset();
        }

        String decisions = """
                {"version":%d,"markReviewed":true,"keep":["TECHNICAL:treasury","report:careerSummary"],
                 "scores":[{"panel":"technical","name":"Treasury","score":8,"evidence":"Ran group treasury."},
                           {"panel":"technical","name":"Reporting","score":7,"evidence":"Built the reporting function."}],
                 "report":{"careerSummary":"A GCC finance leader."}}""";
        JsonNode reviewed = save(admin, cfo, candidateId, decisions.formatted(drafted.get("version").asLong()));
        assertThat(reviewed.get("status").asText()).isEqualTo("reviewed");
        JsonNode treasury = reviewed.get("panels").get(0).get("criteria").get(0);
        assertThat(treasury.get("aiDrafted").asBoolean()).isFalse();
        assertThat(treasury.get("sources")).as("a kept value keeps what it rests on").hasSize(1);

        JsonNode log = body(mvc.perform(get(url(cfo, candidateId) + "/ai-decisions")
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andReturn());
        assertThat(log.findValuesAsString("outcome"))
                .containsExactlyInAnyOrder("kept", "kept", "changed", "cleared");

        long version = reviewed.get("version").asLong();
        JsonNode resubmitted = save(admin, cfo, candidateId, """
                {"version":%d,"markReviewed":true,
                 "scores":[{"panel":"technical","name":"Treasury","score":8,"evidence":"Ran group treasury."},
                           {"panel":"technical","name":"Reporting","score":7,"evidence":"Built the reporting function."}],
                 "report":{"careerSummary":"A GCC finance leader."}}""".formatted(version));
        assertThat(resubmitted.get("version").asLong()).isEqualTo(version);
        JsonNode timeline = body(mvc.perform(get("/api/v1/projects/" + cfo + "/candidates/" + candidateId
                        + "/timeline").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andReturn());
        assertThat(timeline.get("entries").findValuesAsString("kind"))
                .filteredOn("ASSESSMENT_REVIEWED"::equals).hasSize(1);
    }

    @Test
    @DisplayName("once the AI has read an executive it is asked again only when something new is filed, never for "
            + "the same material")
    void aSecondDraftWaitsForSomethingNew() throws Exception {
        firm("Nothing New Firm");
        String cfo = mandate("Chief Financial Officer");
        competencies(cfo, """
                {"technical":[{"name":"Treasury","weight":60},{"name":"Reporting","weight":40}],
                 "behavioural":[{"name":"Leadership","weight":100}],"technicalShare":60}""");
        String candidateId = add(cfo, "Huda Al Marri");
        assertThat(read(admin, cfo, candidateId).get("aiDrafting").asText()).isEqualTo("open");

        model.answerWhenSystemContains(DRAFTING_PROMPT, AI_DRAFT);
        JsonNode drafted;
        try {
            drafted = body(mvc.perform(post(url(cfo, candidateId) + "/ai").header("Authorization", "Bearer " + admin))
                    .andExpect(status().isOk())
                    .andReturn());
        } finally {
            model.reset();
        }
        assertThat(drafted.get("aiDrafting").asText()).as("Leadership and three sections are open, but already read")
                .isEqualTo("nothing_new");

        String refused = codeOf(mvc.perform(post(url(cfo, candidateId) + "/ai")
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isConflict())
                .andReturn());
        assertThat(refused).isEqualTo("CANDIDATE_ASSESSMENT_NOTHING_NEW");
        assertThat(model.prompts()).as("refused before anything is spent").isEmpty();

        note(cfo, candidateId, "Reference call: leads by consensus, firm when it counts.");
        assertThat(read(admin, cfo, candidateId).get("aiDrafting").asText()).isEqualTo("open");
    }

    // ── fixture ──────────────────────────────────────────────────────────────

    private static final String DRAFTING_PROMPT = "drafting an assessment";

    private static final String AI_DRAFT = """
            {"scores":[{"id":"T1","evidence":"Ran group treasury.","score":8,"sources":["P"]},
                       {"id":"T2","evidence":"Built the reporting function.","score":6,"sources":["P"]}],
             "report":{"careerSummary":"A GCC finance leader.","concerns":"Probe the reporting."},
             "reportSources":{"careerSummary":{"sources":["P"]},"concerns":{"sources":["P"]}}}""";

    @Autowired private StubChatModel model;
    @Autowired @FixtureJdbc private JdbcTemplate db;

    private JsonNode confirm(String projectId, String candidateId, long version, String key) throws Exception {
        return body(mvc.perform(post(url(projectId, candidateId) + "/confirm")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"version":%d,"key":"%s"}""".formatted(version, key)))
                .andExpect(status().isOk())
                .andReturn());
    }

    private void awaitAnnouncements(MvcResult stream, int count) {
        Awaitility.await()
                .atMost(Duration.ofMillis(STREAM_WAIT_MS))
                .pollInterval(Duration.ofMillis(100))
                .untilAsserted(() -> assertThat(stream.getResponse().getContentAsString()
                        .split("candidate-enriched", -1)).hasSizeGreaterThan(count));
    }

    private JsonNode report(String token, String projectId) throws Exception {
        return body(mvc.perform(get("/api/v1/projects/" + projectId + "/report")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn());
    }

    /** Mark reviewed &amp; submit with every AI draft sent back as it was drafted. */
    private static String untouched(JsonNode assessment) {
        return """
                {"version":%d,"markReviewed":true,
                 "scores":[{"panel":"technical","name":"Treasury","score":8,"evidence":"Ran group treasury."},
                           {"panel":"technical","name":"Reporting","score":6,"evidence":"Built the reporting function."}],
                 "report":{"careerSummary":"A GCC finance leader.","concerns":"Probe the reporting."}}"""
                .formatted(assessment.get("version").asLong());
    }

    private void firm(String name) throws Exception {
        String address = "alok@" + domain;
        switchOnPeopleAi(createWorkspace(verifiedUser("Alok Kumar", address), name));
        admin = login(address);
    }

    private String mandate(String positionTitle) throws Exception {
        String clientId = body(mvc.perform(post("/api/v1/clients")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"customName":"%s Unit"}""".formatted(positionTitle)))
                .andReturn()).get("id").asText();
        return body(mvc.perform(post("/api/v1/projects")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"clientId":"%s","positionTitle":"%s"}""".formatted(clientId, positionTitle)))
                .andExpect(status().isCreated())
                .andReturn()).get("id").asText();
    }

    private void competencies(String projectId, String body) throws Exception {
        mvc.perform(put("/api/v1/projects/" + projectId + "/position/competencies")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk());
    }

    private String clientOn(String projectId) throws Exception {
        String clientEmail = "client@scorecard-client-" + domain;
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

    private String add(String projectId, String fullName) throws Exception {
        return body(mvc.perform(post("/api/v1/projects/" + projectId + "/candidates")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"%s"}""".formatted(fullName)))
                .andExpect(status().isCreated())
                .andReturn()).get("id").asText();
    }

    private void note(String projectId, String candidateId, String text) throws Exception {
        mvc.perform(post("/api/v1/projects/" + projectId + "/candidates/" + candidateId + "/notes")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("kind", "call", "body", text))))
                .andExpect(status().isCreated());
    }

    private JsonNode read(String token, String projectId, String candidateId) throws Exception {
        return body(mvc.perform(get(url(projectId, candidateId)).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn());
    }

    private JsonNode save(String token, String projectId, String candidateId, String body) throws Exception {
        return body(mvc.perform(put(url(projectId, candidateId))
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn());
    }

    private static String url(String projectId, String candidateId) {
        return "/api/v1/projects/" + projectId + "/candidates/" + candidateId + "/assessment";
    }
}
