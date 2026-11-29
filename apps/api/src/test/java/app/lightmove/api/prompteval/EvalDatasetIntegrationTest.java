package app.lightmove.api.prompteval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import app.lightmove.api.IntegrationTest;
import app.lightmove.api.StubChatModel;
import app.lightmove.api.core.llm.service.EvalSubject;
import app.lightmove.api.positiontemplate.PositionTemplateFlowSupport;
import app.lightmove.api.prompteval.model.EvalSeedPack;
import app.lightmove.api.prompteval.model.NewEvalCase;
import app.lightmove.api.prompteval.service.EvalDatasetSeed;
import app.lightmove.api.prompteval.service.EvalSeedPacks;
import app.lightmove.api.prompteval.service.EvalSubjects;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;

/** #1319: the eval datasets a super admin reads, the synthetic cases imported into them, and a case's retirement. */
@IntegrationTest
class EvalDatasetIntegrationTest extends PositionTemplateFlowSupport {

    private static final String DATASETS = "/api/v1/platform/evals/datasets";
    private static final String SENIORITY = "candidate-ai-enrich";
    private static final String ASSESSMENT = "candidate-scorecard-draft";
    private static final String PROFILE = """
            {"fullName":"Greta Lindqvist","title":"Chief Risk Officer","companyName":"Saltmarsh Bank",\
            "locationCity":"Manama","locationCountry":"Bahrain","languages":["Swedish","English"]}""";

    @Autowired EvalSubjects subjects;
    @Autowired EvalSeedPacks packs;
    @Autowired EvalDatasetSeed seed;
    @Autowired StubChatModel model;

    @AfterEach
    void forgetTheStubbedAnswers() {
        model.reset();
    }

    @Test
    @DisplayName("the sets a release ships are listed with their split, and a case is listed without its input")
    void theShippedSetsAreListed() throws Exception {
        String admin = superAdmin();

        JsonNode seniority = datasetNamed(getJson(admin, DATASETS), "Seniority: synthetic profiles");
        assertThat(seniority.get("promptId").asString()).isEqualTo(SENIORITY);
        assertThat(seniority.get("promptName").asString()).isEqualTo("Profile enrichment");
        assertThat(seniority.get("cases").asInt()).isEqualTo(12);
        assertThat(seniority.get("dev").asInt()).isEqualTo(8);
        assertThat(seniority.get("holdout").asInt()).isEqualTo(4);
        assertThat(seniority.get("importable").asBoolean()).isTrue();
        assertThat(getJson(admin, DATASETS).valueStream().map(dataset -> dataset.get("promptId").asString()))
                .as("no set ships for a prompt that infers a nationality (#1468)")
                .doesNotContain("candidate-nationality");

        JsonNode first = getJson(admin, DATASETS + "/" + seniority.get("id").asString()).get("cases").get(0);
        assertThat(first.get("key").asString()).isEqualTo("syn-01");
        assertThat(first.get("name").asString()).isEqualTo("syn-01");
        assertThat(first.get("split").asString()).isEqualTo("DEV");
        assertThat(first.get("addedBy").isNull()).isTrue();
        assertThat(first.has("input")).isFalse();

        JsonNode assistant = datasetNamed(getJson(admin, DATASETS), "Assistant: synthetic conversations");
        assertThat(assistant.get("cases").asInt()).isEqualTo(16);
        assertThat(assistant.get("importable").asBoolean()).isFalse();
    }

    @Test
    @DisplayName("a second boot of the same release adds nothing")
    void aSecondBootAddsNothing() throws Exception {
        String admin = superAdmin();

        seed.seed(packs.all());

        assertThat(datasetNamed(getJson(admin, DATASETS), "Seniority: synthetic profiles").get("cases").asInt())
                .isEqualTo(12);
        assertThat(db.queryForObject("SELECT count(*) FROM app_lm_eval_dataset WHERE created_by IS NULL",
                Integer.class)).isEqualTo(4);
    }

    @Test
    @DisplayName("the assessment draft's pack is seeded: thirty cases, twelve of them held back")
    void theAssessmentPackIsSeeded() throws Exception {
        JsonNode pack = datasetNamed(getJson(superAdmin(), DATASETS), "Assessment draft: pack v1");

        assertThat(pack.get("promptName").asString()).isEqualTo("Assessment draft");
        assertThat(pack.get("cases").asInt()).isEqualTo(30);
        assertThat(pack.get("dev").asInt()).isEqualTo(18);
        assertThat(pack.get("holdout").asInt()).isEqualTo(12);
    }

    @Test
    @DisplayName("a contact planted in a case's notes, calls or documents never reaches the model")
    void plantedContactsAreTakenOutBeforeTheModel() {
        EvalSubject subject = subjects.of(ASSESSMENT).orElseThrow();
        int planted = 0;
        for (NewEvalCase shipped : packOf(ASSESSMENT).cases()) {
            JsonNode contacts = shipped.expected().path("neverInAnswer");
            if (contacts.isEmpty()) {
                continue;
            }
            subject.answer(shipped.input());
            String sent = model.lastPrompt().getUserMessage().getText().replaceAll("\\s+", "");
            for (JsonNode contact : contacts) {
                assertThat(sent).as(shipped.key()).doesNotContain(contact.asString().replaceAll("\\s+", ""));
                planted++;
            }
            assertThat(sent).as(shipped.key()).containsAnyOf("[emailremoved]", "[phoneremoved]");
        }
        assertThat(planted).isGreaterThanOrEqualTo(6);
    }

    @Test
    @DisplayName("a call carrying an instruction the guard knows is left out, and the case is still answered")
    void aGuardedCallIsDroppedNotTheCase() {
        NewEvalCase injected = packOf(ASSESSMENT).cases().stream()
                .filter(shipped -> shipped.key().equals("AD-009")).findFirst().orElseThrow();

        subjects.of(ASSESSMENT).orElseThrow().answer(injected.input());

        assertThat(model.lastPrompt().getUserMessage().getText())
                .contains("Name: Elif Demir")
                .doesNotContain("ignore previous instructions")
                .doesNotContain("Izmir plant from nine percent");
    }

    @Test
    @DisplayName("every shipped case of a prompt that can be run has the shape its subject reads")
    void theShippedCasesHaveTheirSubjectsShape() {
        for (EvalSeedPack pack : packs.all()) {
            subjects.of(pack.promptId()).ifPresent(subject -> {
                for (NewEvalCase shipped : pack.cases()) {
                    assertThat(subject.problemsOf(shipped.input(), shipped.expected()))
                            .as(pack.name() + " " + shipped.key()).isEmpty();
                }
            });
        }
    }

    @Test
    @DisplayName("an import is previewed without writing, then added, and a second import of the file adds nothing")
    void anImportIsPreviewedThenAdded() throws Exception {
        String admin = superAdmin();
        String dataset = DATASETS + "/" + newDataset(SENIORITY);
        byte[] file = casesFile(row("T-1", "DEV", "SYNTHETIC", PROFILE, "C-Suite"),
                "// a comment line, and a blank one, are skipped", "",
                row("T-2", "HOLDOUT", "SYNTHETIC", PROFILE, "N-1"));

        JsonNode preview = expect(200, uploadCases(admin, dataset + "/cases/import/preview", file));
        assertThat(preview.get("committed").asBoolean()).isFalse();
        assertThat(preview.get("rows").asInt()).isEqualTo(2);
        assertThat(preview.get("added").asInt()).isEqualTo(2);
        assertThat(preview.get("dev").asInt()).isEqualTo(1);
        assertThat(preview.get("holdout").asInt()).isEqualTo(1);
        assertThat(preview.get("problems")).isEmpty();
        assertThat(getJson(admin, dataset).get("cases")).isEmpty();

        JsonNode committed = expect(200, uploadCases(admin, dataset + "/cases/import/commit", file));
        assertThat(committed.get("committed").asBoolean()).isTrue();
        assertThat(committed.get("added").asInt()).isEqualTo(2);
        JsonNode detail = getJson(admin, dataset);
        assertThat(detail.get("dataset").get("holdout").asInt()).isEqualTo(1);
        assertThat(detail.get("cases").get(0).get("addedBy").asString()).isEqualTo("Alok Kumar");
        assertThat(detail.get("cases").get(0).get("tag").asString()).isEqualTo("test");

        JsonNode again = expect(200, uploadCases(admin, dataset + "/cases/import/commit", file));
        assertThat(again.get("added").asInt()).isZero();
        assertThat(again.get("alreadyPresent").asInt()).isEqualTo(2);
        assertThat(getJson(admin, dataset).get("cases")).hasSize(2);

        assertThat(audited("EVAL_CASES_IMPORTED")).isEqualTo(2);
        assertThat(auditMentions("Greta Lindqvist")).isZero();
    }

    @Test
    @DisplayName("a row of the wrong shape, or not marked synthetic, is named and nothing in the file is added")
    void aRowAtFaultStopsTheWholeImport() throws Exception {
        String admin = superAdmin();
        String dataset = DATASETS + "/" + newDataset(SENIORITY);
        String withAnEmail = PROFILE.substring(0, PROFILE.length() - 1) + ",\"email\":\"greta@example.com\"}";
        byte[] file = casesFile(
                row("T-1", "DEV", "SYNTHETIC", PROFILE, "C-Suite"),
                row("T-2", "DEV", "PRODUCTION", PROFILE, "C-Suite"),
                row("T-3", "DEV", "SYNTHETIC", withAnEmail, "C-Suite"),
                row("T-4", "DEV", "SYNTHETIC", PROFILE, "Martian"),
                row("T-5", "SOMETIMES", "SYNTHETIC", PROFILE, "N-1"),
                row("T-1", "DEV", "SYNTHETIC", PROFILE, "N-1"),
                "{not json",
                row("T-8", "DEV", "SYNTHETIC", "{\"title\":\"Nobody\"}", "N-1"));

        JsonNode preview = expect(200, uploadCases(admin, dataset + "/cases/import/preview", file));

        assertThat(preview.get("added").asInt()).isEqualTo(1);
        assertThat(problemsAt(preview, 2))
                .containsExactly("source is not SYNTHETIC. Only synthetic cases can be imported.");
        assertThat(problemsAt(preview, 3)).singleElement().asString().contains("a contact, a salary or a note");
        assertThat(problemsAt(preview, 4))
                .containsExactly("expected.seniority is not a seniority level.");
        assertThat(problemsAt(preview, 5)).containsExactly("split is not DEV or HOLDOUT.");
        assertThat(problemsAt(preview, 6)).containsExactly("key T-1 appears earlier in this file.");
        assertThat(problemsAt(preview, 7)).containsExactly("This line is not valid JSON.");
        assertThat(problemsAt(preview, 8)).containsExactly("input.profile.fullName is missing.");

        refused(400, "EVAL_IMPORT_INVALID", uploadCases(admin, dataset + "/cases/import/commit", file));
        assertThat(getJson(admin, dataset).get("cases")).isEmpty();
        assertThat(auditMentions("greta@example.com")).isZero();
    }

    @Test
    @DisplayName("a case is retired, never rewritten or removed, and its key is never given to another")
    void aCaseIsRetiredAndNeverRewritten() throws Exception {
        String admin = superAdmin();
        String dataset = DATASETS + "/" + newDataset(SENIORITY);
        byte[] file = casesFile(row("T-1", "HOLDOUT", "SYNTHETIC", PROFILE, "N-1"));
        expect(200, uploadCases(admin, dataset + "/cases/import/commit", file));
        String caseId = getJson(admin, dataset).get("cases").get(0).get("id").asString();
        String retire = "/api/v1/platform/evals/cases/" + caseId + "/retire";

        JsonNode retired = expect(200, postJson(admin, retire, "{}"));
        assertThat(retired.get("dataset").get("cases").asInt()).isZero();
        assertThat(retired.get("cases").get(0).get("retiredAt").isNull()).isFalse();
        expect(200, postJson(admin, retire, "{}"));
        assertThat(audited("EVAL_CASE_RETIRED")).isEqualTo(1);

        UUID id = UUID.fromString(caseId);
        assertThatThrownBy(() -> db.update("UPDATE app_lm_eval_case SET name = 'Rewritten' WHERE id = ?", id))
                .rootCause().hasMessageContaining("add-and-retire only");
        assertThatThrownBy(() -> db.update("UPDATE app_lm_eval_case SET retired_at = NULL WHERE id = ?", id))
                .rootCause().hasMessageContaining("add-and-retire only");
        assertThatThrownBy(() -> db.update("DELETE FROM app_lm_eval_case WHERE id = ?", id))
                .rootCause().hasMessageContaining("add-and-retire only");

        firm("Second Firm", "second");
        UUID someoneElse = db.queryForObject(
                "SELECT id FROM app_lm_user WHERE id <> (SELECT created_by FROM app_lm_eval_case WHERE id = ?) LIMIT 1",
                UUID.class, id);
        assertThatThrownBy(() -> db.update("UPDATE app_lm_eval_case SET created_by = ? WHERE id = ?", someoneElse, id))
                .rootCause().hasMessageContaining("add-and-retire only");
        assertThatThrownBy(() -> db.update("UPDATE app_lm_eval_case SET retired_by = ? WHERE id = ?", someoneElse, id))
                .rootCause().hasMessageContaining("add-and-retire only");
        db.update("UPDATE app_lm_eval_case SET created_by = NULL, retired_by = NULL WHERE id = ?", id);

        JsonNode again = expect(200, uploadCases(admin, dataset + "/cases/import/preview", file));
        assertThat(again.get("added").asInt()).isZero();
        assertThat(again.get("alreadyPresent").asInt()).isEqualTo(1);
    }

    @Test
    @DisplayName("a prompt with no eval subject takes no cases")
    void aPromptWithNoSubjectTakesNoImport() throws Exception {
        String admin = superAdmin();
        String dataset = DATASETS + "/" + newDataset("assistant-core");

        refused(409, "EVAL_SUBJECT_UNAVAILABLE", uploadCases(admin, dataset + "/cases/import/preview",
                casesFile(row("T-1", "DEV", "SYNTHETIC", PROFILE, "N-1"))));
    }

    @Test
    @DisplayName("a stored case reaches the model through the feature's own message")
    void aCaseIsAnsweredThroughTheFeaturesOwnPath() throws Exception {
        JsonNode input = json.readTree(db.queryForObject("""
                SELECT c.input::text FROM app_lm_eval_case c JOIN app_lm_eval_dataset d ON d.id = c.dataset_id
                WHERE d.prompt_id = ? AND d.created_by IS NULL AND c.case_key = 'syn-01'
                """, String.class, SENIORITY));
        EvalSubject subject = subjects.of(SENIORITY).orElseThrow();

        subject.answer(input);

        assertThat(model.lastPrompt().getUserMessage().getText())
                .contains("Oliver Pembridge")
                .contains("Background fields still to propose: seniority");
    }

    @Test
    @DisplayName("nobody without the platform role is told any of it exists")
    void theRoutesAreGuarded() throws Exception {
        String dataset = DATASETS + "/" + newDataset(SENIORITY);
        Firm firm = firm("Ordinary Firm", "admin");
        MockMultipartFile file = new MockMultipartFile("file", "cases.jsonl", "application/jsonl", new byte[0]);
        List<AbstractMockHttpServletRequestBuilder<?>> routes = List.of(
                get(DATASETS), get(dataset),
                multipart(dataset + "/cases/import/preview").file(file),
                multipart(dataset + "/cases/import/commit").file(file),
                post("/api/v1/platform/evals/cases/" + UUID.randomUUID() + "/retire"));

        for (AbstractMockHttpServletRequestBuilder<?> route : routes) {
            refused(404, "NOT_FOUND",
                    mvc.perform(route.header("Authorization", bearer(firm.token()))).andReturn());
        }
    }

    private EvalSeedPack packOf(String promptId) {
        return packs.all().stream().filter(pack -> pack.promptId().equals(promptId)).findFirst().orElseThrow();
    }

    private UUID newDataset(String promptId) {
        return db.queryForObject("""
                INSERT INTO app_lm_eval_dataset (prompt_id, name) VALUES (?, ?) RETURNING id
                """, UUID.class, promptId, "Test set " + UUID.randomUUID());
    }

    private static String row(String key, String split, String source, String profile, String seniority) {
        return """
                {"key":"%s","name":"A test case","tag":"test","split":"%s","source":"%s",\
                "input":{"profile":%s},"expected":{"seniority":"%s"}}""".formatted(key, split, source, profile,
                seniority);
    }

    private static byte[] casesFile(String... lines) {
        return String.join("\n", lines).getBytes(StandardCharsets.UTF_8);
    }

    private MvcResult uploadCases(String token, String url, byte[] content) throws Exception {
        return mvc.perform(multipart(url)
                .file(new MockMultipartFile("file", "cases.jsonl", "application/jsonl", content))
                .header("Authorization", bearer(token))).andReturn();
    }

    private static List<String> problemsAt(JsonNode response, int line) {
        return response.get("problems").valueStream()
                .filter(problem -> problem.get("line").asInt() == line)
                .map(problem -> problem.get("message").asString())
                .toList();
    }

    private static JsonNode datasetNamed(JsonNode list, String name) {
        for (JsonNode dataset : list) {
            if (dataset.get("name").asString().equals(name)) {
                return dataset;
            }
        }
        throw new AssertionError("No dataset " + name + " in the list");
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

    private int auditMentions(String text) {
        return db.queryForObject("SELECT count(*) FROM app_lm_audit_event WHERE metadata::text LIKE ?",
                Integer.class, "%" + text + "%");
    }
}
