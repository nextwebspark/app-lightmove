package app.lightmove.api.confidentialreport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.lightmove.api.FixtureJdbc;
import app.lightmove.api.FlowTestSupport;
import app.lightmove.api.IntegrationTest;
import app.lightmove.api.StubChatModel;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;

/**
 * A confidential report end to end (V258): started from the Assessment tab, drafted by the worker from the record and
 * the CV, reviewed, created into the person's Documents and created again as a new version — with contacts never sent
 * to the model, the workspace's AI switch and a restriction honoured, and no client seat reaching any of it.
 */
@IntegrationTest
class ConfidentialReportIntegrationTest extends FlowTestSupport {

    private static final String CV_FACTS = "lift facts out of the CV";
    private static final String NARRATIVE = "writing parts of a confidential report";
    private static final String CV = """
            MARGOT ELLERY
            margot.ellery@mail.example · +971 50 123 4567

            EXPERIENCE
            Harbourline Holdings, Dubai
            Group Finance Director, 2019 – Present
            - Refinanced USD 1.2bn of group debt.

            LANGUAGES
            English (native)
            """;

    @Autowired StubChatModel model;
    @Autowired @FixtureJdbc JdbcTemplate db;

    private String admin;
    private String workspaceId;

    @AfterEach
    void resetModel() {
        model.reset();
    }

    @Test
    @DisplayName("a draft from the record and the CV is reviewed, created into Documents, and created again as a version")
    void aReportIsDraftedReviewedAndCreated() throws Exception {
        firm("Report Firm", true);
        answerCvAndNarrative();
        String cfo = mandate("Chief Financial Officer");
        JsonNode candidate = margotOn(cfo);
        String cvVersion = uploadCv(cfo, candidate, "Margot_CV.txt", CV.getBytes(StandardCharsets.UTF_8));

        JsonNode started = body(start(cfo, candidate, cvVersion).andExpect(status().isAccepted()).andReturn());
        assertThat(started.get("status").asText()).isEqualTo("queued");
        JsonNode drafted = awaitDraft(cfo, candidate);

        assertThat(drafted.get("status").asText()).isEqualTo("review");
        assertThat(valueOf(drafted, "contact")).startsWith("margot.ellery@mail.example · +971");
        assertThat(sourceOf(drafted, "currentRole")).isEqualTo("cv");
        assertThat(sourceOf(drafted, "brings")).isEqualTo("ai");
        assertThat(drafted.at("/draft/career/0/title").asText()).isEqualTo("Harbourline Holdings");
        assertThat(model.prompts()).filteredOn(prompt -> isReportPrompt(prompt.getSystemMessage().getText()))
                .hasSize(2);
        assertThat(model.prompts()).allSatisfy(prompt -> assertThat(prompt.getUserMessage().getText())
                .doesNotContain("margot.ellery@").doesNotContain("123 4567").doesNotContain("1450000")
                .doesNotContain("m.ellery@harbourline"));

        JsonNode created = body(create(cfo, candidate, drafted.get("version").asLong(), "[]")
                .andExpect(status().isOk()).andReturn());
        assertThat(created.get("status").asText()).isEqualTo("created");
        JsonNode document = reportDocumentOf(cfo, candidate);
        assertThat(document.get("id").asText()).isEqualTo(created.get("documentId").asText());
        assertThat(document.get("title").asText()).isEqualTo("Confidential report · Chief Financial Officer");
        assertThat(document.at("/versions/0/fileName").asText()).isEqualTo("Margot_Ellery_Confidential_report.docx");
        String body = documentXmlOf(cfo, candidate, document);
        assertThat(body).contains("Margot Ellery").contains("margot.ellery@mail.example")
                .doesNotContain("m.ellery@harbourline.example");
        assertThat(db.queryForObject("SELECT count(*) FROM app_lm_usage_event WHERE workspace_id = ?::uuid"
                + " AND kind = 'AI_ENRICH'", Long.class, workspaceId)).isEqualTo(1);

        JsonNode again = body(create(cfo, candidate, created.get("version").asLong(), """
                [{"key":"mobility","value":"Open to Riyadh"}]""").andExpect(status().isOk()).andReturn());
        assertThat(again.get("documentId").asText()).isEqualTo(document.get("id").asText());
        assertThat(reportDocumentOf(cfo, candidate).get("versions")).hasSize(2);
        assertThat(sourceOf(again, "mobility")).isEqualTo("you");
        assertThat(codeOf(mvc.perform(delete(reportUrl(cfo, candidate)).header("Authorization", bearer()))
                .andExpect(status().isConflict()).andReturn())).isEqualTo("CONFIDENTIAL_REPORT_ALREADY_CREATED");
    }

    @Test
    @DisplayName("a draft started over a created report is not discarded, and the export still names the AI behind it")
    void aCreatedReportOutlivesANewDraft() throws Exception {
        firm("Second Draft Firm", true);
        answerCvAndNarrative();
        String cfo = mandate("Chief Financial Officer");
        JsonNode candidate = margotOn(cfo);
        String cvVersion = uploadCv(cfo, candidate, "Margot_CV.txt", CV.getBytes(StandardCharsets.UTF_8));
        start(cfo, candidate, cvVersion).andExpect(status().isAccepted());
        JsonNode created = body(create(cfo, candidate, awaitDraft(cfo, candidate).get("version").asLong(), "[]")
                .andExpect(status().isOk()).andReturn());

        db.update("UPDATE app_lm_workspace SET ai_draft_assessments = false WHERE id = ?::uuid", workspaceId);
        start(cfo, candidate, null).andExpect(status().isAccepted());
        assertThat(awaitDraft(cfo, candidate).at("/draft/notices").toString()).contains("aiOff");

        assertThat(codeOf(mvc.perform(delete(reportUrl(cfo, candidate)).header("Authorization", bearer()))
                .andExpect(status().isConflict()).andReturn())).isEqualTo("CONFIDENTIAL_REPORT_ALREADY_CREATED");
        assertThat(read(cfo, candidate).get("documentId").asText()).isEqualTo(created.get("documentId").asText());
        assertThat(subjectAccessExportOf(candidate).get("aiLogic").valueStream().map(use -> use.get("use").asText()))
                .contains("REPORT_CV_FACTS", "REPORT_NARRATIVE");
    }

    @Test
    @DisplayName("a draft is kept against the version read, and is not created while it names nobody")
    void aDraftIsKeptAgainstItsVersion() throws Exception {
        firm("Draft Firm", false);
        String cfo = mandate("Chief Financial Officer");
        JsonNode candidate = margotOn(cfo);
        start(cfo, candidate, null).andExpect(status().isAccepted());
        JsonNode drafted = awaitDraft(cfo, candidate);
        long version = drafted.get("version").asLong();

        MvcResult unnamed = create(cfo, candidate, version, """
                [{"key":"candidateName","value":" "}]""").andExpect(status().isConflict()).andReturn();
        assertThat(codeOf(unnamed)).isEqualTo("CONFIDENTIAL_REPORT_NOT_SETTLED");
        JsonNode kept = read(cfo, candidate);
        assertThat(valueOf(kept, "candidateName")).isEmpty();
        assertThat(kept.get("status").asText()).isEqualTo("review");

        MvcResult stale = mvc.perform(put(reportUrl(cfo, candidate) + "/draft").header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(draftBody(version, "[]")))
                .andExpect(status().isConflict()).andReturn();
        assertThat(codeOf(stale)).isEqualTo("CONFIDENTIAL_REPORT_STALE");

        mvc.perform(delete(reportUrl(cfo, candidate)).header("Authorization", bearer()))
                .andExpect(status().isNoContent());
        assertThat(read(cfo, candidate).get("status").asText()).isEqualTo("none");
    }

    @Test
    @DisplayName("with AI off for the workspace, the draft comes from the record alone and nothing reaches the model")
    void withAiOffTheRecordAloneFillsIt() throws Exception {
        firm("No AI Firm", false);
        String cfo = mandate("Chief Financial Officer");
        JsonNode candidate = margotOn(cfo);
        String cvVersion = uploadCv(cfo, candidate, "Margot_CV.txt", CV.getBytes(StandardCharsets.UTF_8));

        start(cfo, candidate, cvVersion).andExpect(status().isAccepted());
        JsonNode drafted = awaitDraft(cfo, candidate);

        assertThat(model.prompts()).isEmpty();
        assertThat(drafted.at("/draft/notices").toString()).contains("aiOff");
        assertThat(valueOf(drafted, "currentRole")).isEqualTo("Group Finance Director, Harbourline Holdings");
        assertThat(sourceOf(drafted, "summary")).isEqualTo("none");
        assertThat(db.queryForObject("SELECT count(*) FROM app_lm_usage_event WHERE workspace_id = ?::uuid",
                Long.class, workspaceId)).isZero();
    }

    @Test
    @DisplayName("a CV with no text fails the draft for the researcher to start again, and a draft being made is not")
    void aFailedDraftCanBeStartedAgain() throws Exception {
        firm("Scan Firm", true);
        answerCvAndNarrative();
        String cfo = mandate("Chief Financial Officer");
        JsonNode candidate = margotOn(cfo);
        String scan = uploadCv(cfo, candidate, "Margot_scan.pdf",
                "%PDF-1.7\nnot really a pdf".getBytes(StandardCharsets.US_ASCII));

        start(cfo, candidate, scan).andExpect(status().isAccepted());
        JsonNode failed = awaitDraft(cfo, candidate);
        assertThat(failed.get("status").asText()).isEqualTo("failed");
        assertThat(failed.path("failure").asString()).isEqualTo("cvUnreadable");

        AtomicReference<String> whileDrafting = new AtomicReference<>();
        model.whileNextPromptIsAnsweredWhenSystemContains(NARRATIVE, () -> whileDrafting.set(attempt(cfo, candidate)));
        start(cfo, candidate, null).andExpect(status().isAccepted());
        assertThat(awaitDraft(cfo, candidate).get("status").asText()).isEqualTo("review");
        assertThat(whileDrafting.get()).isEqualTo("CONFIDENTIAL_REPORT_IN_PROGRESS");
    }

    @Test
    @DisplayName("a person whose processing is restricted is refused a draft")
    void aRestrictedPersonIsRefused() throws Exception {
        firm("Restricted Firm", true);
        String cfo = mandate("Chief Financial Officer");
        JsonNode candidate = margotOn(cfo);
        mvc.perform(put("/api/v1/candidates/" + candidate.get("personId").asText() + "/processing-restriction")
                        .header("Authorization", bearer()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"restricted":true,"reason":"Contests the accuracy of what we hold."}"""))
                .andExpect(status().isOk());

        assertThat(codeOf(start(cfo, candidate, null).andExpect(status().isConflict()).andReturn()))
                .isEqualTo("PERSON_PROCESSING_RESTRICTED");
        assertThat(read(cfo, candidate).get("status").asText()).isEqualTo("none");
    }

    @Test
    @DisplayName("a client seat on the position reaches none of it")
    void aClientSeatReachesNothing() throws Exception {
        firm("Client Report Firm", true);
        String cfo = mandate("Chief Financial Officer");
        JsonNode candidate = margotOn(cfo);
        String client = "Bearer " + clientOn(cfo);

        mvc.perform(get(reportUrl(cfo, candidate)).header("Authorization", client)).andExpect(status().isForbidden());
        mvc.perform(post(reportUrl(cfo, candidate)).header("Authorization", client)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        mvc.perform(delete(reportUrl(cfo, candidate)).header("Authorization", client))
                .andExpect(status().isForbidden());
    }

    private void answerCvAndNarrative() {
        model.answerWhenSystemContains(CV_FACTS, """
                {"currentRole":{"title":"Group Finance Director","company":"Harbourline Holdings",
                                "snippet":"Group Finance Director, 2019 – Present"},
                 "languages":[{"language":"English","level":"native","snippet":"English (native)"}],
                 "employers":[{"name":"Harbourline Holdings","roles":[
                   {"title":"Group Finance Director","dates":"2019 – Present",
                    "achievements":["Refinanced USD 1.2bn of group debt."],
                    "snippet":"Group Finance Director, 2019 – Present"}]}]}""");
        model.answerWhenSystemContains(NARRATIVE, """
                {"brings":{"points":["Group debt refinancing."],
                           "sources":[{"from":"CV","quote":"Refinanced USD 1.2bn of group debt."}]}}""");
    }

    private void firm(String name, boolean ai) throws Exception {
        String address = "alok@" + domain;
        workspaceId = createWorkspace(verifiedUser("Alok Kumar", address), name);
        if (ai) {
            db.update("UPDATE app_lm_workspace SET ai_draft_assessments = true WHERE id = ?::uuid", workspaceId);
        }
        admin = login(address);
    }

    private String mandate(String positionTitle) throws Exception {
        String clientId = body(mvc.perform(post("/api/v1/clients").header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"customName":"Group Finance"}"""))
                .andReturn()).get("id").asText();
        return body(mvc.perform(post("/api/v1/projects").header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"clientId":"%s","positionTitle":"%s"}""".formatted(clientId, positionTitle)))
                .andExpect(status().isCreated())
                .andReturn()).get("id").asText();
    }

    private JsonNode margotOn(String projectId) throws Exception {
        return body(mvc.perform(post("/api/v1/projects/" + projectId + "/candidates").header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Margot Ellery","title":"Group Finance Director",
                                 "employerName":"Harbourline Holdings","locationCity":"Dubai",
                                 "locationCountry":"United Arab Emirates",
                                 "emails":[{"value":"m.ellery@harbourline.example","kind":"work","primary":true},
                                           {"value":"margot.ellery@mail.example","kind":"personal"}],
                                 "phones":[{"value":"+971501234567","kind":"personal"}],
                                 "compensation":{"currency":"AED","baseSalary":1450000,"noticePeriod":"3 months",
                                                 "expectations":{"mobility":"region","availableFrom":"Jan 2027"}}}"""))
                .andExpect(status().isCreated())
                .andReturn());
    }

    private String uploadCv(String projectId, JsonNode candidate, String fileName, byte[] content) throws Exception {
        return body(mvc.perform(multipart(documentsUrl(projectId, candidate))
                        .file(new MockMultipartFile("file", fileName, "application/octet-stream", content))
                        .param("category", "cv")
                        .header("Authorization", bearer()))
                .andExpect(status().isCreated())
                .andReturn()).at("/document/versions/0/id").asText();
    }

    private ResultActions start(String projectId, JsonNode candidate, String cvVersionId) throws Exception {
        return mvc.perform(post(reportUrl(projectId, candidate)).header("Authorization", bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content(cvVersionId == null ? "{}" : """
                        {"template":"standard","cvVersionId":"%s"}""".formatted(cvVersionId)));
    }

    /** The code a second start answers while the first is still drafting, asked from the worker's own pause. */
    private String attempt(String projectId, JsonNode candidate) {
        try {
            return codeOf(start(projectId, candidate, null).andReturn());
        } catch (Exception failure) {
            throw new IllegalStateException(failure);
        }
    }

    private ResultActions create(String projectId, JsonNode candidate, long version, String fields)
            throws Exception {
        return mvc.perform(post(reportUrl(projectId, candidate) + "/create").header("Authorization", bearer())
                .contentType(MediaType.APPLICATION_JSON).content(draftBody(version, fields)));
    }

    private static String draftBody(long version, String fields) {
        return """
                {"version":%d,"fields":%s}""".formatted(version, fields);
    }

    private JsonNode read(String projectId, JsonNode candidate) throws Exception {
        return body(mvc.perform(get(reportUrl(projectId, candidate)).header("Authorization", bearer()))
                .andExpect(status().isOk())
                .andReturn());
    }

    private JsonNode awaitDraft(String projectId, JsonNode candidate) {
        AtomicReference<JsonNode> latest = new AtomicReference<>();
        Awaitility.await().atMost(Duration.ofSeconds(20)).pollInterval(Duration.ofMillis(100)).until(() -> {
            latest.set(read(projectId, candidate));
            String status = latest.get().get("status").asText();
            return !status.equals("queued") && !status.equals("running");
        });
        return latest.get();
    }

    private JsonNode reportDocumentOf(String projectId, JsonNode candidate) throws Exception {
        JsonNode documents = body(mvc.perform(get(documentsUrl(projectId, candidate)).header("Authorization", bearer()))
                .andExpect(status().isOk())
                .andReturn());
        List<JsonNode> reports = new ArrayList<>();
        documents.forEach(document -> {
            if (document.get("category").asText().equals("confidential_report")) {
                reports.add(document);
            }
        });
        assertThat(reports).hasSize(1);
        return reports.getFirst();
    }

    private JsonNode subjectAccessExportOf(JsonNode candidate) throws Exception {
        MvcResult streaming = mvc.perform(get("/api/v1/candidates/" + candidate.get("personId").asText()
                        + "/subject-access-export").header("Authorization", bearer()))
                .andExpect(request().asyncStarted()).andReturn();
        byte[] zip = mvc.perform(asyncDispatch(streaming)).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsByteArray();
        return json.readTree(entryOf(zip, "person.json"));
    }

    private String documentXmlOf(String projectId, JsonNode candidate, JsonNode document) throws Exception {
        byte[] docx = mvc.perform(get(documentsUrl(projectId, candidate) + "/" + document.get("id").asText()
                        + "/versions/" + document.at("/versions/0/id").asText() + "/content")
                        .header("Authorization", bearer()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        return entryOf(docx, "word/document.xml");
    }

    private static String entryOf(byte[] zip, String name) throws IOException {
        try (ZipInputStream entries = new ZipInputStream(new ByteArrayInputStream(zip))) {
            for (ZipEntry entry = entries.getNextEntry(); entry != null; entry = entries.getNextEntry()) {
                if (entry.getName().equals(name)) {
                    return new String(entries.readAllBytes(), StandardCharsets.UTF_8);
                }
            }
        }
        throw new AssertionError("no " + name + " in the document");
    }

    private String clientOn(String projectId) throws Exception {
        String clientEmail = "client@report-client-" + domain;
        mvc.perform(post("/api/v1/projects/" + projectId + "/representatives/invitations")
                        .header("Authorization", bearer())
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

    private static String valueOf(JsonNode report, String key) {
        return fieldOf(report, key).path("value").asString("");
    }

    private static String sourceOf(JsonNode report, String key) {
        return fieldOf(report, key).path("source").asString();
    }

    private static boolean isReportPrompt(String system) {
        return system != null && (system.contains(CV_FACTS) || system.contains(NARRATIVE));
    }

    private static JsonNode fieldOf(JsonNode report, String key) {
        for (JsonNode field : report.at("/draft/fields")) {
            if (field.get("key").asText().equals(key)) {
                return field;
            }
        }
        throw new AssertionError("no field " + key);
    }

    private String bearer() {
        return "Bearer " + admin;
    }

    private static String reportUrl(String projectId, JsonNode candidate) {
        return "/api/v1/projects/" + projectId + "/candidates/" + candidate.get("id").asText()
                + "/confidential-report";
    }

    private static String documentsUrl(String projectId, JsonNode candidate) {
        return "/api/v1/projects/" + projectId + "/candidates/" + candidate.get("id").asText() + "/documents";
    }
}
