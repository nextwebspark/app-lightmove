package app.lightmove.api.promptregistry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import app.lightmove.api.IntegrationTest;
import app.lightmove.api.StubChatModel;
import app.lightmove.api.common.constant.Seniority;
import app.lightmove.api.core.llm.constant.PromptKind;
import app.lightmove.api.core.llm.model.BundledPrompt;
import app.lightmove.api.core.llm.service.BundledPrompts;
import app.lightmove.api.core.llm.model.PromptTrialResult;
import app.lightmove.api.core.llm.service.PromptRegistryStore;
import app.lightmove.api.core.llm.service.PromptRegistrySync;
import app.lightmove.api.core.llm.service.PromptTrial;
import app.lightmove.api.core.llm.service.PromptTrialRunner;
import app.lightmove.api.core.llm.service.RegistryPromptSource;
import app.lightmove.api.core.reload.PlatformConfigReload;
import app.lightmove.api.enrichment.sourcing.model.SourcingBrief;
import app.lightmove.api.enrichment.sourcing.service.SearchWordsDrafter;
import app.lightmove.api.positiontemplate.PositionTemplateFlowSupport;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;

/** #1317: the prompts a super admin reads, saves, tries, puts live and rolls back, with the registry serving. */
@IntegrationTest
@TestPropertySource(properties = "lightmove.ai.prompt-registry.enabled=true")
class PromptManagementIntegrationTest extends PositionTemplateFlowSupport {

    private static final String PROMPTS = "/api/v1/platform/prompts";
    private static final String SEARCH_WORDS_ID = "executive-sourcing-words";
    private static final String SEARCH_WORDS = PROMPTS + "/" + SEARCH_WORDS_ID;
    private static final String RETIRED_SHORTLIST_ID = "recruiter-shortlist";
    private static final SourcingBrief BRIEF = new SourcingBrief("Chief Financial Officer", Seniority.C_SUITE,
            "Finance", "Riyadh", "Saudi Arabia", List.of("Owns the group's capital structure"), null,
            List.of("Treasury"));
    private static final String DRAFTED_WORDS = """
            {"levels":["C_LEVEL"],"functionTerms":["finance"],"localLevelWords":[],"standaloneTitles":["CFO"],
             "excludedWords":[],"suggestions":[],"roleSummary":"The group's finance chief."}
            """;
    private static final String ASSISTANT = PROMPTS + "/assistant-core";
    private static final String ASSESSMENT = PROMPTS + "/candidate-scorecard-draft";

    @Autowired SearchWordsDrafter searchWords;
    @Autowired StubChatModel model;
    @Autowired PlatformConfigReload reload;
    @Autowired RegistryPromptSource registry;
    @Autowired PromptRegistrySync sync;
    @Autowired BundledPrompts bundled;
    @Autowired List<PromptTrial> trials;
    @Autowired PromptTrialRunner runner;
    @Autowired PromptRegistryStore store;
    @Autowired TransactionTemplate transactions;

    @AfterEach
    void serveTheShippedPromptsAgain() {
        forgetSearchWordsCounts();
        db.update("DELETE FROM app_lm_platform_prompt_label WHERE prompt_id IN (?, ?, ?, ?)",
                SEARCH_WORDS_ID, RETIRED_SHORTLIST_ID, "assistant-core", "candidate-scorecard-draft");
        sync.sync(bundled.all());
        registry.reload();
        model.reset();
    }

    @Test
    @DisplayName("the list names every prompt with what serves, and a prompt's page carries its history")
    void listsThePromptsAndTheirHistory() throws Exception {
        String admin = superAdmin();

        JsonNode list = getJson(admin, PROMPTS);
        assertThat(list).hasSize(15);
        JsonNode assessment = promptIn(list, "candidate-scorecard-draft");
        assertThat(assessment.get("name").asString()).isEqualTo("Assessment draft");
        assertThat(assessment.get("origin").asString()).isEqualTo("BUNDLED");
        assertThat(assessment.get("shippedChanged").asBoolean()).isFalse();
        assertThat(assessment.get("modelUnavailable").asBoolean()).isFalse();
        assertThat(assessment.get("modelId").isNull()).isTrue();

        JsonNode page = getJson(admin, ASSESSMENT);
        assertThat(page.get("versions")).isNotEmpty();
        assertThat(page.get("needs").asString()).isEqualTo("STRUCTURED_ANSWER");
        assertThat(page.get("defaults").get("temperature").asDouble()).isZero();
        assertThat(page.get("userMessageTemplate").asString()).contains("{profile}").contains("{transcripts}");
        assertThat(page.get("trial").get("name").asString()).isEqualTo("Strong direct evidence");
        assertThat(page.get("aiUse").get("title").asString()).isNotBlank();

        JsonNode assistant = getJson(admin, ASSISTANT);
        assertThat(assistant.get("variables")).extracting(JsonNode::asString).containsExactly("brief", "hiring");
        assertThat(assistant.get("needs").asString()).isEqualTo("TOOL_CALLING");
        assertThat(assistant.get("trial").isNull()).isTrue();

        assertThat(getJson(admin, "/api/v1/platform/ai-models")).isNotEmpty()
                .allSatisfy(listed -> assertThat(listed.get("temperature").get("max").asDouble()).isPositive());
    }

    @Test
    @DisplayName("a save is version N+1 and changes nothing that serves")
    void aSaveLeavesProductionAlone() throws Exception {
        String admin = superAdmin();
        int live = getJson(admin, SEARCH_WORDS).get("prompt").get("liveVersion").asInt();

        JsonNode saved = expect(201, postJson(admin, SEARCH_WORDS + "/versions", """
                {"body":"Draft the search words, briefly.","provider":"VERTEX_GEMINI","modelId":"gemini-3.8-flash",
                 "settings":{"temperature":0.3},"changeNote":"Shorter, and on the newer model"}
                """));

        JsonNode newest = saved.get("versions").get(0);
        assertThat(newest.get("origin").asString()).isEqualTo("EDITED");
        assertThat(newest.get("live").asBoolean()).isFalse();
        assertThat(newest.get("author").asString()).isEqualTo("Alok Kumar");
        assertThat(newest.get("modelName").asString()).isEqualTo("Gemini 3.8 Flash");
        assertThat(newest.get("settings").get("temperature").asDouble()).isEqualTo(0.3);
        assertThat(saved.get("prompt").get("liveVersion").asInt()).isEqualTo(live);
        assertThat(getJson(admin, SEARCH_WORDS + "/versions/" + newest.get("version").asInt()).get("body").asString())
                .isEqualTo("Draft the search words, briefly.");

        draftSearchWords();
        assertThat(model.lastPrompt().getSystemMessage().getText()).isEqualTo(bundled.bodyOf(SEARCH_WORDS_ID));
        assertThat(audited("PROMPT_VERSION_SAVED")).isEqualTo(1);
        assertThat(auditMentions("Draft the search words")).isZero();
    }

    @Test
    @DisplayName("a model-only change is a version of its own")
    void aModelOnlyChangeSaves() throws Exception {
        String admin = superAdmin();
        String body = json.writeValueAsString(Map.of("body", bundled.bodyOf(SEARCH_WORDS_ID),
                "provider", "VERTEX_GEMINI", "modelId", "gemini-3.1-flash-lite", "changeNote", "Cheaper model"));

        JsonNode saved = expect(201, postJson(admin, SEARCH_WORDS + "/versions", body));

        assertThat(saved.get("versions").get(0).get("modelId").asString()).isEqualTo("gemini-3.1-flash-lite");
    }

    @Test
    @DisplayName("an edit that drops or adds a variable is refused, naming the prompt's own")
    void aBrokenContractIsRefused() throws Exception {
        String admin = superAdmin();
        String shipped = bundled.bodyOf("assistant-core");

        JsonNode dropped = refused(400, "PROMPT_CONTRACT_BROKEN", postJson(admin, ASSISTANT + "/versions",
                save(shipped.replace("{hiring}", "the hiring context"))));
        assertThat(dropped.get("fieldErrors").get("body").asString()).contains("must keep {hiring}");

        JsonNode added = refused(400, "PROMPT_CONTRACT_BROKEN", postJson(admin, ASSISTANT + "/versions",
                save(shipped + "\nAlso read {secrets}.")));
        assertThat(added.get("fieldErrors").get("body").asString())
                .contains("{brief}").contains("{hiring}").doesNotContain("secrets");

        expect(201, postJson(admin, ASSISTANT + "/versions", save(shipped + "\nBe brief.")));
    }

    @Test
    @DisplayName("a setting outside the model's bounds, and a model a prompt cannot use, are refused by field")
    void settingsAndModelsAreHeldToTheCatalogue() throws Exception {
        String admin = superAdmin();

        JsonNode hot = refused(400, "VALIDATION_FAILED", postJson(admin, SEARCH_WORDS + "/versions", """
                {"body":"Draft the search words.","settings":{"temperature":1.5},"changeNote":"Too warm"}
                """));
        assertThat(hot.get("fieldErrors").has("settings.temperature")).isTrue();

        JsonNode unknown = refused(400, "PROMPT_MODEL_UNAVAILABLE", postJson(admin, SEARCH_WORDS + "/versions",
                """
                {"body":"Draft the search words.","provider":"VERTEX_GEMINI","modelId":"gemini-0-unlisted",
                 "changeNote":"A model nobody listed"}
                """));
        assertThat(unknown.get("fieldErrors").has("modelId")).isTrue();

        refused(400, "VALIDATION_FAILED", postJson(admin, SEARCH_WORDS + "/versions", """
                {"body":"Draft the search words.","changeNote":" "}
                """));
    }

    @Test
    @DisplayName("a prompt's page counts each version's calls by model, with what people did with its answers")
    void usageIsReadPerVersionAndModel() throws Exception {
        forgetSearchWordsCounts();
        String admin = superAdmin();
        int live = getJson(admin, SEARCH_WORDS).get("prompt").get("liveVersion").asInt();
        counted(SEARCH_WORDS_ID, live, "gemini-3.5-flash", 0, 40, 2);
        counted(SEARCH_WORDS_ID, live, "gemini-3.8-flash", 3, 10, 0);
        counted(SEARCH_WORDS_ID, live, "gemini-3.8-flash", 45, 500, 9);
        decided(SEARCH_WORDS_ID, live, 0, 6, 2);

        JsonNode usage = getJson(admin, SEARCH_WORDS + "/usage?days=30");

        assertThat(usage.get("days").asInt()).isEqualTo(30);
        assertThat(usage.get("decisionsCounted").asBoolean())
                .as("no screen asks a person to keep or change the search words").isFalse();
        assertThat(getJson(admin, PROMPTS + "/outreach-opener/usage").get("decisionsCounted").asBoolean()).isTrue();
        JsonNode version = usage.get("versions").get(0);
        assertThat(version.get("version").asInt()).isEqualTo(live);
        assertThat(version.get("live").asBoolean()).isTrue();
        assertThat(version.get("accepted").asLong()).isEqualTo(6);
        assertThat(version.get("changed").asLong()).isEqualTo(2);
        assertThat(version.get("models")).hasSize(2);
        JsonNode busiest = version.get("models").get(0);
        assertThat(busiest.get("modelId").asString()).isEqualTo("gemini-3.5-flash");
        assertThat(busiest.get("calls").asLong()).isGreaterThanOrEqualTo(40);
        assertThat(busiest.get("schemaFailures").asLong()).isEqualTo(2);
        assertThat(version.get("models").get(1).get("calls").asLong()).as("the row 45 days old is outside the span")
                .isEqualTo(10);
        assertThat(getJson(admin, SEARCH_WORDS + "/usage").get("days").asInt()).isEqualTo(30);
        assertThat(getJson(admin, SEARCH_WORDS + "/usage?days=4000").get("days").asInt()).isEqualTo(90);
        refused(404, "NOT_FOUND", mvc.perform(get(PROMPTS + "/no-such-prompt/usage")
                .header("Authorization", bearer(admin))).andReturn());
    }

    @Test
    @DisplayName("a version put live that fails more often than the one it replaced is flagged on the list")
    void aWorseLiveVersionIsFlagged() throws Exception {
        forgetSearchWordsCounts();
        String admin = superAdmin();
        int shipped = getJson(admin, SEARCH_WORDS).get("prompt").get("liveVersion").asInt();
        assertThat(promptIn(getJson(admin, PROMPTS), SEARCH_WORDS_ID).get("health").isNull())
                .as("a version that replaced none has nothing to be compared with").isTrue();
        int edited = expect(201, postJson(admin, SEARCH_WORDS + "/versions", save("Draft the search words, briefly.")))
                .get("versions").get(0).get("version").asInt();
        expect(200, putJson(admin, SEARCH_WORDS + "/production",
                "{\"version\":" + edited + ",\"reason\":\"Reads better\"}"));
        counted(SEARCH_WORDS_ID, shipped, "gemini-3.5-flash", 1, 200, 4);
        counted(SEARCH_WORDS_ID, edited, "gemini-3.5-flash", 0, 30, 6);

        JsonNode few = promptIn(getJson(admin, PROMPTS), SEARCH_WORDS_ID).get("health");
        assertThat(few.get("comparedWithVersion").asInt()).isEqualTo(shipped);
        assertThat(few.get("liveSince").asString()).isEqualTo(LocalDate.now(ZoneOffset.UTC).toString());
        assertThat(few.get("warnings")).as("thirty calls are too few to call it worse").isEmpty();

        counted(SEARCH_WORDS_ID, edited, "gemini-3.8-flash", 0, 70, 14);
        decided(SEARCH_WORDS_ID, shipped, 1, 30, 10);
        decided(SEARCH_WORDS_ID, edited, 0, 10, 15);

        JsonNode health = promptIn(getJson(admin, PROMPTS), SEARCH_WORDS_ID).get("health");
        assertThat(health.get("warnings")).extracting(JsonNode::asString)
                .containsExactly("MORE_FAILURES", "FEWER_ACCEPTED");
        assertThat(health.get("days").asInt()).isEqualTo(1);
        assertThat(health.get("daysLive").asInt()).isEqualTo(1);
        assertThat(health.get("liveCalls").asLong()).isEqualTo(100);
        assertThat(health.get("liveFailureRate").asDouble()).isEqualTo(0.2);
        assertThat(health.get("previousFailureRate").asDouble()).isEqualTo(0.02);
        assertThat(health.get("liveAcceptRate").asDouble()).isEqualTo(0.4);
        assertThat(health.get("previousAcceptRate").asDouble()).isEqualTo(0.75);
        assertThat(getJson(admin, SEARCH_WORDS).get("prompt").get("health").get("warnings")).hasSize(2);

        db.update("""
                INSERT INTO app_lm_platform_prompt_label_move (prompt_id, label, from_version, to_version, moved_at)
                VALUES ('executive-sourcing-words', 'production', ?, ?, now() - interval '1416 hours')
                """, shipped, edited);
        JsonNode longLive = promptIn(getJson(admin, PROMPTS), SEARCH_WORDS_ID).get("health");
        assertThat(longLive.get("days").asInt()).as("the comparison stops at its first thirty days").isEqualTo(30);
        assertThat(longLive.get("daysLive").asInt()).isEqualTo(60);
    }

    private void forgetSearchWordsCounts() {
        db.update("DELETE FROM app_lm_platform_prompt_call_daily WHERE prompt_id = ?", SEARCH_WORDS_ID);
        db.update("DELETE FROM app_lm_platform_prompt_outcome_daily WHERE prompt_id = ?", SEARCH_WORDS_ID);
    }

    private void draftSearchWords() {
        model.answerWith(DRAFTED_WORDS);
        assertThat(searchWords.draft(BRIEF, List.of("Saudi Arabia"))).isPresent();
    }

    private void counted(String promptId, int version, String modelId, int daysAgo, int calls, int schemaFailures) {
        db.update("""
                INSERT INTO app_lm_platform_prompt_call_daily
                    (prompt_id, version, provider, model_id, day, calls, finish_stop, schema_failures)
                VALUES (?, ?, 'VERTEX_GEMINI', ?, (now() AT TIME ZONE 'UTC')::date - ?, ?, ?, ?)
                """, promptId, version, modelId, daysAgo, calls, calls, schemaFailures);
    }

    private void decided(String promptId, int version, int daysAgo, int accepted, int changed) {
        db.update("""
                INSERT INTO app_lm_platform_prompt_outcome_daily (prompt_id, version, day, accepted, changed)
                VALUES (?, ?, (now() AT TIME ZONE 'UTC')::date - ?, ?, ?)
                """, promptId, version, daysAgo, accepted, changed);
    }

    @Test
    @DisplayName("putting a version live changes the next call's text and model, and a rollback restores both")
    void putLiveAndRollBack() throws Exception {
        String admin = superAdmin();
        int shipped = getJson(admin, SEARCH_WORDS).get("prompt").get("liveVersion").asInt();
        int edited = expect(201, postJson(admin, SEARCH_WORDS + "/versions", """
                {"body":"Draft the search words, briefly.","provider":"VERTEX_GEMINI","modelId":"gemini-3.8-flash",
                 "changeNote":"Shorter"}
                """)).get("versions").get(0).get("version").asInt();

        JsonNode live = expect(200, putJson(admin, SEARCH_WORDS + "/production",
                "{\"version\":" + edited + ",\"reason\":\"Reads better on the test set\"}"));
        reload.recheck();

        assertThat(live.get("prompt").get("liveVersion").asInt()).isEqualTo(edited);
        assertThat(live.get("prompt").get("origin").asString()).isEqualTo("EDITED");
        draftSearchWords();
        assertThat(model.lastPrompt().getSystemMessage().getText()).isEqualTo("Draft the search words, briefly.");
        assertThat(model.lastPrompt().getOptions().getModel()).isEqualTo("gemini-3.8-flash");

        refused(409, "PROMPT_ALREADY_LIVE", putJson(admin, SEARCH_WORDS + "/production",
                "{\"version\":" + edited + ",\"reason\":\"Again\"}"));
        refused(400, "VALIDATION_FAILED", putJson(admin, SEARCH_WORDS + "/production",
                "{\"version\":" + shipped + "}"));

        expect(200, putJson(admin, SEARCH_WORDS + "/production",
                "{\"version\":" + shipped + ",\"reason\":\"Answers got longer\"}"));
        reload.recheck();

        draftSearchWords();
        assertThat(model.lastPrompt().getSystemMessage().getText()).isEqualTo(bundled.bodyOf(SEARCH_WORDS_ID));
        assertThat(model.lastPrompt().getOptions().getModel()).isNotEqualTo("gemini-3.8-flash");
        assertThat(audited("PROMPT_PUT_LIVE")).isEqualTo(1);
        assertThat(audited("PROMPT_ROLLED_BACK")).isEqualTo(1);
        assertThat(db.queryForObject("""
                SELECT reason FROM app_lm_platform_prompt_label_move
                WHERE prompt_id = 'executive-sourcing-words' ORDER BY id DESC LIMIT 1
                """, String.class)).isEqualTo("Answers got longer");
    }

    @Test
    @DisplayName("a live version on a model the catalogue no longer lists is flagged in the list, and answered anyway")
    void aLiveVersionOnAnUnlistedModelIsFlagged() throws Exception {
        String admin = superAdmin();
        int shipped = store.productionOf(SEARCH_WORDS_ID).orElseThrow().version();
        int edited = shipped + 300;
        db.update("""
                INSERT INTO app_lm_platform_prompt_version
                    (prompt_id, version, body, provider, model_id, origin, change_note)
                VALUES ('executive-sourcing-words', ?, 'Draft the search words, on an old model.', 'VERTEX_GEMINI',
                        'gemini-1.0-retired', 'EDITED', 'tested')
                """, edited);
        transactions.executeWithoutResult(status -> {
            store.moveProduction(SEARCH_WORDS_ID, shipped, edited, null, "tested");
            reload.bump(RegistryPromptSource.SCOPE);
        });
        reload.recheck();

        JsonNode searchWordsRow = promptIn(getJson(admin, PROMPTS), SEARCH_WORDS_ID);
        assertThat(searchWordsRow.get("modelUnavailable").asBoolean()).isTrue();
        assertThat(searchWordsRow.get("modelRetiresInDays").isNull()).isTrue();

        draftSearchWords();
        assertThat(model.lastPrompt().getSystemMessage().getText())
                .isEqualTo("Draft the search words, on an old model.");
        assertThat(model.lastPrompt().getOptions().getModel()).isNotEqualTo("gemini-1.0-retired");
    }

    @Test
    @DisplayName("a version whose model has left the catalogue since it was saved cannot be put live or rolled back to")
    void aVersionOnAnUnusableModelCannotGoLive() throws Exception {
        String admin = superAdmin();
        int shipped = store.productionOf(SEARCH_WORDS_ID).orElseThrow().version();
        int stale = db.queryForObject(
                "SELECT max(version) + 1 FROM app_lm_platform_prompt_version WHERE prompt_id = ?",
                Integer.class, SEARCH_WORDS_ID);
        db.update("""
                INSERT INTO app_lm_platform_prompt_version
                    (prompt_id, version, body, provider, model_id, origin, change_note)
                VALUES ('executive-sourcing-words', ?, 'Draft the search words, on an old model.', 'VERTEX_GEMINI',
                        'gemini-1.0-retired', 'EDITED', 'tested')
                """, stale);

        JsonNode problem = refused(400, "PROMPT_MODEL_UNAVAILABLE", putJson(admin, SEARCH_WORDS + "/production",
                "{\"version\":" + stale + ",\"reason\":\"Roll back to the old text\"}"));

        assertThat(problem.get("detail").asString()).contains("Save a new version on another model");
        assertThat(store.productionOf(SEARCH_WORDS_ID).orElseThrow().version()).isEqualTo(shipped);
        assertThat(audited("PROMPT_PUT_LIVE") + audited("PROMPT_ROLLED_BACK")).isZero();
    }

    @Test
    @DisplayName("an older release's text put live by a person serves, until a release's sync moves production again")
    void anOlderShippedVersionPutLiveServes() throws Exception {
        String admin = superAdmin();
        String older = "An older release's search words prompt.";
        sync.sync(List.of(new BundledPrompt(SEARCH_WORDS_ID, older, BundledPrompts.sha256Of(older))));
        sync.sync(bundled.all());
        int olderVersion = db.queryForObject("""
                SELECT version FROM app_lm_platform_prompt_version
                WHERE prompt_id = 'executive-sourcing-words' AND body = ?
                """, Integer.class, older);

        expect(200, putJson(admin, SEARCH_WORDS + "/production",
                "{\"version\":" + olderVersion + ",\"reason\":\"The new text regressed\"}"));
        reload.recheck();
        draftSearchWords();
        assertThat(model.lastPrompt().getSystemMessage().getText()).isEqualTo(older);

        sync.sync(bundled.all());
        registry.reload();
        draftSearchWords();
        assertThat(model.lastPrompt().getSystemMessage().getText()).isEqualTo(bundled.bodyOf(SEARCH_WORDS_ID));
    }

    @Test
    @DisplayName("Try it runs the version asked for through the feature's own call path, and serves it to nobody else")
    void tryItRunsOneVersion() throws Exception {
        String admin = superAdmin();
        String shipped = bundled.bodyOf("candidate-scorecard-draft");
        int edited = expect(201, postJson(admin, ASSESSMENT + "/versions",
                save(shipped + "\nTRIED-VERSION-MARKER"))).get("versions").get(0).get("version").asInt();
        model.answerWhenSystemContains("TRIED-VERSION-MARKER", """
                {"scores":[{"id":"T1","score":8,"evidence":"Ran the 2023 refinancing herself"}],
                 "report":{"careerSummary":"A listed-company finance chief."}}
                """);

        JsonNode tried = expect(200, postJson(admin, ASSESSMENT + "/versions/" + edited + "/trial", "{}"));

        assertThat(tried.get("version").asInt()).isEqualTo(edited);
        assertThat(tried.get("rawAnswer").asString()).contains("Ran the 2023 refinancing herself");
        assertThat(tried.get("parsedAnswer").get("scores").get(0).get("score").asInt()).isEqualTo(8);
        assertThat(tried.get("inputTokens").asLong()).isEqualTo(StubChatModel.PROMPT_TOKENS);
        String sent = model.lastPrompt().getUserMessage().getText();
        assertThat(sent).contains("Layla Haddad").contains("Capital markets");
        assertThat(model.lastPrompt().getSystemMessage().getText()).endsWith("TRIED-VERSION-MARKER");
        assertThat(audited("PROMPT_TRIED")).isEqualTo(1);
        assertThat(callsCounted("candidate-scorecard-draft", edited)).as("a trial is not a call served").isZero();

        assertThat(registry.current("candidate-scorecard-draft", PromptKind.STRUCTURED).body()).isEqualTo(shipped);
        refused(409, "PROMPT_TRIAL_UNAVAILABLE", postJson(admin, ASSISTANT + "/versions/1/trial", "{}"));
    }

    @Test
    @DisplayName("every prompt answered as a document can be tried: its fictional input reaches the model")
    void everyStructuredPromptCanBeTried() {
        assertThat(trials).hasSize(14);
        for (PromptTrial trial : trials) {
            String id = trial.promptId();
            model.reset();
            int live = store.productionOf(id).orElseThrow().version();

            PromptTrialResult tried = runner.run(trial, store.version(id, live).orElseThrow());

            assertThat(tried.rawAnswer()).as(id).isNotBlank();
            assertThat(trial.userMessageTemplate()).as(id).isNotBlank();
            assertThat(model.prompts()).as(id).isNotEmpty();
            assertThat(model.prompts().getFirst().getSystemMessage().getText()).as(id).isEqualTo(bundled.bodyOf(id));
            assertThat(model.prompts().getFirst().getUserMessage().getText()).as(id)
                    .doesNotContain("@").doesNotContainPattern("[{][a-zA-Z]+[}]");
        }
    }

    @Test
    @DisplayName("Try it spends the caller's own budget, a minute at a time")
    void tryItIsBudgeted() throws Exception {
        String admin = superAdmin();
        String trial = ASSESSMENT + "/versions/" + getJson(admin, ASSESSMENT).get("prompt").get("liveVersion").asInt()
                + "/trial";
        int refusedAt = 0;
        for (int attempt = 1; attempt <= 12 && refusedAt == 0; attempt++) {
            if (postJson(admin, trial, "{}").getResponse().getStatus() == 429) {
                refusedAt = attempt;
            }
        }

        assertThat(refusedAt).isEqualTo(11);
    }

    @Test
    @DisplayName("a retired prompt's stored versions stay, but it is not listed and its pages are not found (#1470)")
    void aRetiredPromptIsNeitherListedNorOpened() throws Exception {
        String admin = superAdmin();
        String asShipped = "The shortlist verdict, as an older release shipped it.";
        sync.sync(List.of(new BundledPrompt(RETIRED_SHORTLIST_ID, asShipped, BundledPrompts.sha256Of(asShipped))));
        int stored = store.productionOf(RETIRED_SHORTLIST_ID).orElseThrow().version();

        assertThat(getJson(admin, PROMPTS)).extracting(prompt -> prompt.get("id").asString())
                .doesNotContain(RETIRED_SHORTLIST_ID);
        String retired = PROMPTS + "/" + RETIRED_SHORTLIST_ID;
        for (MockHttpServletRequestBuilder route : List.of(get(retired), get(retired + "/versions/" + stored),
                get(retired + "/usage"), post(retired + "/versions/" + stored + "/trial"),
                post(retired + "/versions").contentType(MediaType.APPLICATION_JSON).content(save("Text")),
                put(retired + "/production").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":" + stored + ",\"reason\":\"Bring it back\"}"))) {
            refused(404, "NOT_FOUND", mvc.perform(route.header("Authorization", bearer(admin))).andReturn());
        }
        assertThat(store.version(RETIRED_SHORTLIST_ID, stored)).as("the history is append-only and kept").isPresent();
    }

    @Test
    @DisplayName("nobody without the platform role is told any of it exists, and saving does not carry putting live")
    void theRoutesAreGuarded() throws Exception {
        Firm firm = firm("Ordinary Firm", "admin");
        List<MockHttpServletRequestBuilder> routes = List.of(
                get(PROMPTS), get(SEARCH_WORDS), get(SEARCH_WORDS + "/versions/1"), get("/api/v1/platform/ai-models"),
                get(SEARCH_WORDS + "/usage"),
                post(SEARCH_WORDS + "/versions").contentType(MediaType.APPLICATION_JSON).content(save("Text")),
                post(SEARCH_WORDS + "/versions/1/trial"),
                put(SEARCH_WORDS + "/production").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":1,\"reason\":\"No\"}"));
        for (MockHttpServletRequestBuilder route : routes) {
            refused(404, "NOT_FOUND",
                    mvc.perform(route.header("Authorization", bearer(firm.token()))).andReturn());
        }

        String admin = superAdmin();
        db.update("""
                DELETE FROM app_lm_role_action WHERE action_id =
                    (SELECT id FROM app_lm_action WHERE scope = 'PLATFORM' AND name = 'PROMPT_PROMOTE')
                """);
        try {
            expect(200, mvc.perform(get(PROMPTS).header("Authorization", bearer(admin))).andReturn());
            refused(404, "NOT_FOUND", putJson(admin, SEARCH_WORDS + "/production",
                    "{\"version\":1,\"reason\":\"No\"}"));
        } finally {
            db.update("""
                    INSERT INTO app_lm_role_action (role_id, action_id)
                    SELECT r.id, a.id FROM app_lm_role r, app_lm_action a
                    WHERE r.scope = 'PLATFORM' AND r.name = 'SUPER_ADMIN'
                      AND a.scope = 'PLATFORM' AND a.name = 'PROMPT_PROMOTE'
                    """);
        }
    }

    private String save(String body) {
        return json.writeValueAsString(Map.of("body", body, "changeNote", "Tested"));
    }

    private static JsonNode promptIn(JsonNode list, String promptId) {
        for (JsonNode prompt : list) {
            if (prompt.get("id").asString().equals(promptId)) {
                return prompt;
            }
        }
        throw new AssertionError("No prompt " + promptId + " in the list");
    }

    private JsonNode refused(int status, String code, MvcResult result) throws Exception {
        JsonNode problem = expect(status, result);
        assertThat(problem.get("code").asString()).isEqualTo(code);
        return problem;
    }

    private int audited(String eventType) {
        return db.queryForObject("""
                SELECT count(*) FROM app_lm_audit_event
                WHERE event_type = ? AND actor_user_id = (SELECT id FROM app_lm_user WHERE email = ?)
                """, Integer.class, eventType, "owner@" + domain);
    }

    private long callsCounted(String promptId, int version) {
        return db.queryForObject("""
                SELECT coalesce(sum(calls), 0) FROM app_lm_platform_prompt_call_daily WHERE prompt_id = ? AND version = ?
                """, Long.class, promptId, version);
    }

    private int auditMentions(String text) {
        return db.queryForObject("SELECT count(*) FROM app_lm_audit_event WHERE metadata::text LIKE ?",
                Integer.class, "%" + text + "%");
    }
}
