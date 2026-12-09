package app.lightmove.api.confidentialreport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.lightmove.api.FixtureJdbc;
import app.lightmove.api.FlowTestSupport;
import app.lightmove.api.IntegrationTest;
import app.lightmove.api.RecordingPdfConverter;
import app.lightmove.api.StubChatModel;
import app.lightmove.api.TestPdfs;
import app.lightmove.api.confidentialreport.service.ConfidentialReportDraftExpiry;
import app.lightmove.api.confidentialreport.service.ConfidentialReportWorker;
import app.lightmove.api.confidentialreport.service.FictionalReportTemplate;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem;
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
 * A confidential report end to end (V273): started from the Assessment tab, drafted by the worker from the record and
 * the CV, reviewed, created into the person's Documents and created again as a new version — with contacts never sent
 * to the model, the workspace's AI switch and a restriction honoured, and no client seat reaching any of it.
 */
@IntegrationTest
class ConfidentialReportIntegrationTest extends FlowTestSupport {

    private static final String CV_FACTS = "lift facts out of the CV";
    private static final String NARRATIVE = "writing parts of a confidential report";
    private static final String TEMPLATE_MAP = "reading the layout of an executive search firm's Word template";
    private static final String TEMPLATE_PARTS = "filling in your firm's own report template";
    private static final String FIRM_TEMPLATE_READING = """
            {"language":"en","sections":[{"title":"CANDIDATE REPORT","from":"d.p1"}],
             "parts":[
              {"paragraph":"d.p3","kind":"value","field":"candidate.name","asks":"Name","sure":true},
              {"paragraph":"d.p15","kind":"narrative","field":"custom","label":"Reason for leaving",
               "instruction":"Why they left this role, in one line.","asks":"Reason for leaving","ifEmpty":"blank",
               "sure":true},
              {"paragraph":"d.p23","replace":"xxx","kind":"narrative","field":"custom","label":"Hobbies",
               "instruction":"The candidate's interests, in a few words.","asks":"Hobbies","ifEmpty":"blank",
               "sure":true}],
             "repeats":[{"field":"career.employers","from":"d.t2.r1","to":"d.t2.r4","sure":true,"parts":[
               {"paragraph":"d.p13","kind":"value","field":"career.employers.span","asks":"Dates","sure":true},
               {"paragraph":"d.p14","kind":"value","field":"career.employers.name","asks":"Company","sure":true}]},
                        {"field":"career.employers.roles","from":"d.t2.r2","to":"d.t2.r3","sure":true,"parts":[
               {"paragraph":"d.p16","kind":"value","field":"career.employers.roles.title","asks":"Job title",
                "sure":true}]}]}""";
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
    @Autowired ConfidentialReportWorker worker;
    @Autowired ConfidentialReportDraftExpiry expiry;
    @Autowired RecordingPdfConverter pdfConverter;
    @Autowired @FixtureJdbc JdbcTemplate db;

    private String admin;
    private String workspaceId;
    private String clientId;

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

        MvcResult recategorised = mvc.perform(patch(documentsUrl(cfo, candidate) + "/" + document.get("id").asText())
                        .header("Authorization", bearer()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"category":"cv"}"""))
                .andExpect(status().isBadRequest()).andReturn();
        assertThat(codeOf(recategorised)).isEqualTo("VALIDATION_FAILED");
        assertThat(reportDocumentOf(cfo, candidate).get("category").asText()).isEqualTo("confidential_report");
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
    @DisplayName("a draft is replaced only by someone who read it: a stale start is refused and the edits stay")
    void aDraftIsNotReplacedUnseen() throws Exception {
        firm("Unseen Draft Firm", false);
        String cfo = mandate("Chief Financial Officer");
        JsonNode candidate = margotOn(cfo);
        start(cfo, candidate, null).andExpect(status().isAccepted());
        long read = awaitDraft(cfo, candidate).get("version").asLong();
        mvc.perform(put(reportUrl(cfo, candidate) + "/draft").header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(draftBody(read, """
                                [{"key":"mobility","value":"Open to Riyadh"}]""")))
                .andExpect(status().isOk());

        assertThat(codeOf(startOver(cfo, candidate, null, null).andExpect(status().isConflict()).andReturn()))
                .isEqualTo("CONFIDENTIAL_REPORT_STALE");
        assertThat(codeOf(startOver(cfo, candidate, null, read).andExpect(status().isConflict()).andReturn()))
                .isEqualTo("CONFIDENTIAL_REPORT_STALE");
        JsonNode kept = read(cfo, candidate);
        assertThat(kept.get("status").asText()).isEqualTo("review");
        assertThat(valueOf(kept, "mobility")).isEqualTo("Open to Riyadh");

        startOver(cfo, candidate, null, kept.get("version").asLong()).andExpect(status().isAccepted());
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
        mvc.perform(put(reportUrl(cfo, candidate) + "/draft").header("Authorization", client)
                        .contentType(MediaType.APPLICATION_JSON).content(draftBody(0, "[]")))
                .andExpect(status().isForbidden());
        mvc.perform(post(reportUrl(cfo, candidate) + "/create").header("Authorization", client)
                        .contentType(MediaType.APPLICATION_JSON).content(draftBody(0, "[]")))
                .andExpect(status().isForbidden());
        mvc.perform(delete(reportUrl(cfo, candidate)).header("Authorization", client))
                .andExpect(status().isForbidden());
        mvc.perform(get(reportUrl(cfo, candidate) + "/pdf").header("Authorization", client))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("a member not seated on the position is refused it, and to another workspace it is not there")
    void anUnseatedMemberAndAnOutsiderReachNothing() throws Exception {
        firm("Seat Report Firm", false);
        String cfo = mandate("Chief Financial Officer");
        JsonNode candidate = margotOn(cfo);
        String saraEmail = "sara@" + domain;
        inviteAndAccept(admin, "Sara Al-Mansour", saraEmail, "MEMBER");
        String outsiderEmail = "nadia@other-" + domain;
        createWorkspace(verifiedUser("Nadia Rahman", outsiderEmail), "Theirs Report Firm");

        everyRouteAnswers(cfo, candidate, "Bearer " + login(saraEmail), 403);
        everyRouteAnswers(cfo, candidate, "Bearer " + login(outsiderEmail), 404);
        assertThat(read(cfo, candidate).get("status").asText()).isEqualTo("none");
    }

    @Test
    @DisplayName("only one of the person's CVs can be read for a report: another document is refused on cvVersionId")
    void onlyACvIsRead() throws Exception {
        firm("CV Only Firm", true);
        String cfo = mandate("Chief Financial Officer");
        JsonNode candidate = margotOn(cfo);
        String reference = upload(cfo, candidate, "Margot_reference.txt", "reference",
                "Package: AED 1,450,000 base.".getBytes(StandardCharsets.UTF_8));

        MvcResult refused = start(cfo, candidate, reference).andExpect(status().isBadRequest()).andReturn();

        assertThat(codeOf(refused)).isEqualTo("VALIDATION_FAILED");
        assertThat(body(refused).at("/fieldErrors/cvVersionId").asText()).isNotBlank();
        assertThat(read(cfo, candidate).get("status").asText()).isEqualTo("none");
        assertThat(model.prompts()).isEmpty();
    }

    @Test
    @DisplayName("two Creates of one version at once file one document; the second is told the draft moved on")
    void twoCreatesAtOnceFileOneDocument() throws Exception {
        firm("Double Create Firm", false);
        String cfo = mandate("Chief Financial Officer");
        JsonNode candidate = margotOn(cfo);
        start(cfo, candidate, null).andExpect(status().isAccepted());
        long version = awaitDraft(cfo, candidate).get("version").asLong();

        CountDownLatch together = new CountDownLatch(1);
        ExecutorService presses = Executors.newFixedThreadPool(2);
        try {
            List<Future<MvcResult>> answers = new ArrayList<>();
            for (int press = 0; press < 2; press++) {
                answers.add(presses.submit(() -> {
                    together.await();
                    return create(cfo, candidate, version, "[]").andReturn();
                }));
            }
            together.countDown();
            List<Integer> statuses = new ArrayList<>();
            List<String> codes = new ArrayList<>();
            for (Future<MvcResult> answer : answers) {
                MvcResult result = answer.get(30, TimeUnit.SECONDS);
                statuses.add(result.getResponse().getStatus());
                if (result.getResponse().getStatus() != 200) {
                    codes.add(codeOf(result));
                }
            }
            assertThat(statuses).containsExactlyInAnyOrder(200, 409);
            assertThat(codes).containsExactly("CONFIDENTIAL_REPORT_STALE");
        } finally {
            presses.shutdownNow();
        }
        assertThat(reportDocumentOf(cfo, candidate).get("versions")).hasSize(1);
    }

    @Test
    @DisplayName("a draft being made is not discarded, and the draft it becomes is still there")
    void aDraftBeingMadeIsNotDiscarded() throws Exception {
        firm("Discard Firm", true);
        answerCvAndNarrative();
        String cfo = mandate("Chief Financial Officer");
        JsonNode candidate = margotOn(cfo);
        AtomicReference<String> whileDrafting = new AtomicReference<>();
        model.whileNextPromptIsAnsweredWhenSystemContains(NARRATIVE,
                () -> whileDrafting.set(discardCode(cfo, candidate)));

        start(cfo, candidate, null).andExpect(status().isAccepted());

        assertThat(awaitDraft(cfo, candidate).get("status").asText()).isEqualTo("review");
        assertThat(whileDrafting.get()).isEqualTo("CONFIDENTIAL_REPORT_IN_PROGRESS");
    }

    @Test
    @DisplayName("a person restricted while their CV is read fails the draft, and nothing more goes to the model")
    void aPersonRestrictedWhileDraftingFailsIt() throws Exception {
        firm("Restricted Later Firm", true);
        answerCvAndNarrative();
        String cfo = mandate("Chief Financial Officer");
        JsonNode candidate = margotOn(cfo);
        String cvVersion = uploadCv(cfo, candidate, "Margot_CV.txt", CV.getBytes(StandardCharsets.UTF_8));
        model.whileNextPromptIsAnsweredWhenSystemContains(CV_FACTS, () -> restrict(candidate));

        start(cfo, candidate, cvVersion).andExpect(status().isAccepted());
        JsonNode failed = awaitDraft(cfo, candidate);

        assertThat(failed.get("status").asText()).isEqualTo("failed");
        assertThat(failed.path("failure").asString()).isEqualTo("processingRestricted");
        assertThat(model.prompts()).noneMatch(prompt -> prompt.getSystemMessage().getText().contains(NARRATIVE));
    }

    @Test
    @DisplayName("a draft that failed after the CV was read still names both AI uses in the subject access export")
    void aFailedDraftStillNamesTheAiItUsed() throws Exception {
        firm("Failed Narrative Firm", true);
        answerCvAndNarrative();
        model.failWhenSystemContains(NARRATIVE, new IllegalStateException("the model is down"));
        String cfo = mandate("Chief Financial Officer");
        JsonNode candidate = margotOn(cfo);
        String cvVersion = uploadCv(cfo, candidate, "Margot_CV.txt", CV.getBytes(StandardCharsets.UTF_8));

        start(cfo, candidate, cvVersion).andExpect(status().isAccepted());
        JsonNode failed = awaitDraft(cfo, candidate);

        assertThat(failed.path("failure").asString()).isEqualTo("aiUnavailable");
        assertThat(subjectAccessExportOf(candidate).get("aiLogic").valueStream().map(use -> use.get("use").asText()))
                .contains("REPORT_CV_FACTS", "REPORT_NARRATIVE");
    }

    @Test
    @DisplayName("a claim an instance stopped beating on is taken again, and given up after the third")
    void aStaleClaimIsGivenUpAfterThree() throws Exception {
        firm("Stale Claim Firm", false);
        String cfo = mandate("Chief Financial Officer");
        JsonNode candidate = margotOn(cfo);
        start(cfo, candidate, null).andExpect(status().isAccepted());
        awaitDraft(cfo, candidate);

        stopBeating(candidate, 2);
        assertThat(awaitDraft(cfo, candidate).get("status").asText()).isEqualTo("review");

        stopBeating(candidate, 3);
        JsonNode givenUp = awaitDraft(cfo, candidate);
        assertThat(givenUp.get("status").asText()).isEqualTo("failed");
        assertThat(givenUp.path("failure").asString()).isEqualTo("stoppedUnexpectedly");
    }

    @Test
    @DisplayName("the PDF carries the ticked documents after the report, each bookmarked, and leaves out one deleted")
    void aCreatedReportsPdfCarriesItsAttachments() throws Exception {
        firm("Attachments Report Firm", false);
        String cfo = mandate("Chief Financial Officer");
        JsonNode candidate = margotOn(cfo);
        JsonNode cv = uploaded(cfo, candidate, "Margot_CV.pdf", "cv", TestPdfs.pages(2));
        JsonNode reference = uploaded(cfo, candidate, "Reference_Harbourline.png", "reference",
                TestPdfs.png(800, 1100));
        JsonNode notes = uploaded(cfo, candidate, "Call_notes.txt", "other", "Notes".getBytes(StandardCharsets.UTF_8));
        start(cfo, candidate, null).andExpect(status().isAccepted());
        JsonNode drafted = awaitDraft(cfo, candidate);
        assertThat(idsOf(drafted.at("/draft/attachments"))).containsExactly(idOf(cv));

        JsonNode kept = body(mvc.perform(put(reportUrl(cfo, candidate) + "/draft").header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(attachingBody(drafted.get("version").asLong(), idOf(reference), idOf(cv), idOf(notes),
                                UUID.randomUUID().toString())))
                .andExpect(status().isOk())
                .andReturn());
        assertThat(idsOf(kept.at("/draft/attachments"))).containsExactly(idOf(reference), idOf(cv));

        JsonNode created = body(create(cfo, candidate, kept.get("version").asLong(), "[]")
                .andExpect(status().isOk()).andReturn());
        assertThat(created.at("/attachments").valueStream().map(attached -> attached.get("fileName").asText()
                + ":" + attached.get("onFile").asBoolean()))
                .containsExactly("Reference_Harbourline.png:true", "Margot_CV.pdf:true");
        try (PDDocument pdf = Loader.loadPDF(pdfOf(cfo, candidate))) {
            assertThat(pdf.getNumberOfPages()).isEqualTo(1 + 1 + 2);
            assertThat(bookmarksOf(pdf)).first().isEqualTo("Confidential report:0");
            assertThat(bookmarksOf(pdf)).element(1).asString().startsWith("Reference – ").endsWith(":1");
            assertThat(bookmarksOf(pdf)).last().isEqualTo("Curriculum vitae:2");
        }
        assertThat(db.queryForObject("""
                SELECT count(*) FROM app_lm_audit_event WHERE event_type = 'PERSON_DOCUMENT_DOWNLOADED'
                   AND metadata ->> 'carriedBy' = ?""", Long.class, created.get("documentId").asText()))
                .isEqualTo(2);

        mvc.perform(delete(documentsUrl(cfo, candidate) + "/" + idOf(reference)).header("Authorization", bearer()))
                .andExpect(status().isNoContent());
        assertThat(read(cfo, candidate).at("/attachments/0/onFile").asBoolean()).isFalse();
        try (PDDocument pdf = Loader.loadPDF(pdfOf(cfo, candidate))) {
            assertThat(pdf.getNumberOfPages()).isEqualTo(1 + 2);
        }
    }

    @Test
    @DisplayName("a PDF with a password is refused at Create, naming it, before anything is filed")
    void anAttachmentThatWouldNotBindIsRefusedAtCreate() throws Exception {
        firm("Locked Attachment Firm", false);
        String cfo = mandate("Chief Financial Officer");
        JsonNode candidate = margotOn(cfo);
        JsonNode locked = uploaded(cfo, candidate, "Reference_locked.pdf", "reference",
                TestPdfs.withPassword("open-me"));
        start(cfo, candidate, null).andExpect(status().isAccepted());
        long version = awaitDraft(cfo, candidate).get("version").asLong();

        MvcResult refused = mvc.perform(post(reportUrl(cfo, candidate) + "/create").header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(attachingBody(version, idOf(locked))))
                .andExpect(status().isUnprocessableContent())
                .andReturn();

        assertThat(codeOf(refused)).isEqualTo("CONFIDENTIAL_REPORT_ATTACHMENT_PROTECTED");
        assertThat(body(refused).get("documentId").asText()).isEqualTo(idOf(locked));
        assertThat(read(cfo, candidate).get("documentId").isNull()).isTrue();
        mvc.perform(get(reportUrl(cfo, candidate) + "/pdf").header("Authorization", bearer()))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("a preview draws the draft with the panel's edits as a PDF, and keeps and files nothing")
    void aPreviewKeepsNothing() throws Exception {
        firm("Preview Firm", false);
        String cfo = mandate("Chief Financial Officer");
        JsonNode candidate = margotOn(cfo);
        start(cfo, candidate, null).andExpect(status().isAccepted());
        JsonNode drafted = awaitDraft(cfo, candidate);
        long version = drafted.get("version").asLong();
        assertThat(drafted.get("expiresAt").asText()).isNotEmpty();

        byte[] pdf = mvc.perform(post(reportUrl(cfo, candidate) + "/preview").header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(draftBody(version, """
                                [{"key":"mobility","value":"Open to Riyadh"}]""")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();

        assertThat(new String(pdf, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
        assertThat(entryOf(pdfConverter.lastSource(), "word/document.xml")).contains("Open to Riyadh");
        Instant changed = db.queryForObject("SELECT draft_changed_at FROM app_lm_confidential_report WHERE project_id = "
                + "?::uuid", Timestamp.class, cfo).toInstant();
        assertThat(Instant.parse(drafted.get("expiresAt").asText())).isEqualTo(changed.plus(Duration.ofDays(30)));
        JsonNode after = read(cfo, candidate);
        assertThat(after.get("version").asLong()).isEqualTo(version);
        assertThat(sourceOf(after, "mobility")).isEqualTo("record");
        assertThat(after.get("documentId").isNull()).isTrue();
        assertThat(db.queryForObject("SELECT count(*) FROM app_lm_audit_event WHERE event_type = "
                + "'CONFIDENTIAL_REPORT_PREVIEWED' AND workspace_id = ?::uuid", Long.class, workspaceId)).isEqualTo(1);
        assertThat(codeOf(mvc.perform(post(reportUrl(cfo, candidate) + "/preview").header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(draftBody(version + 1, "[]")))
                .andExpect(status().isConflict()).andReturn())).isEqualTo("CONFIDENTIAL_REPORT_STALE");
        assertThat(codeOf(mvc.perform(post(reportUrl(cfo, candidate) + "/preview").header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(draftBody(version, """
                                [{"key":"candidateName","value":""}]""")))
                .andExpect(status().isConflict()).andReturn())).isEqualTo("CONFIDENTIAL_REPORT_NOT_SETTLED");
    }

    @Test
    @DisplayName("a draft being made is left to its worker however old; a failed one expires like any other")
    void aDraftBeingMadeIsLeftAndAFailedOneExpires() throws Exception {
        firm("Expiry Edge Firm", false);
        String cfo = mandate("Chief Financial Officer");
        JsonNode making = margotOn(cfo);
        start(cfo, making, null).andExpect(status().isAccepted());
        awaitDraft(cfo, making);
        db.update("UPDATE app_lm_confidential_report SET status = 'RUNNING', claim_token = gen_random_uuid(), "
                + "heartbeat_at = now(), draft_changed_at = now() - interval '40 days' WHERE project_id = ?::uuid", cfo);
        String cto = mandate("Chief Technology Officer");
        JsonNode failing = margotOn(cto);
        start(cto, failing, null).andExpect(status().isAccepted());
        awaitDraft(cto, failing);
        db.update("UPDATE app_lm_confidential_report SET status = 'FAILED', failure = 'AI_UNAVAILABLE', "
                + "draft_changed_at = now() - interval '31 days' WHERE project_id = ?::uuid", cto);
        String cmo = mandate("Chief Marketing Officer");
        JsonNode touched = margotOn(cmo);
        start(cmo, touched, null).andExpect(status().isAccepted());
        awaitDraft(cmo, touched);
        db.update("UPDATE app_lm_confidential_report SET updated_at = now() - interval '40 days' "
                + "WHERE project_id = ?::uuid", cmo);

        expiry.expireAt(Instant.now());

        assertThat(read(cfo, making).get("status").asText()).isEqualTo("running");
        assertThat(read(cto, failing).get("status").asText()).isEqualTo("none");
        assertThat(read(cmo, touched).get("status").asText()).as("updated_at is not the draft's clock")
                .isEqualTo("review");
    }

    @Test
    @DisplayName("a draft unchanged for 30 days expires: one never created goes, one over a created report leaves it")
    void anUnchangedDraftExpires() throws Exception {
        firm("Expiry Firm", false);
        String cfo = mandate("Chief Financial Officer");
        JsonNode never = margotOn(cfo);
        start(cfo, never, null).andExpect(status().isAccepted());
        awaitDraft(cfo, never);
        String cto = mandate("Chief Technology Officer");
        JsonNode created = margotOn(cto);
        start(cto, created, null).andExpect(status().isAccepted());
        JsonNode filed = body(create(cto, created, awaitDraft(cto, created).get("version").asLong(), "[]")
                .andExpect(status().isOk()).andReturn());
        start(cto, created, null).andExpect(status().isAccepted());
        long staleVersion = awaitDraft(cto, created).get("version").asLong();
        expiry.expireAt(Instant.now());
        assertThat(read(cfo, never).get("status").asText()).isEqualTo("review");

        expiry.expireAt(Instant.now().plus(Duration.ofDays(31)));

        assertThat(read(cfo, never).get("status").asText()).isEqualTo("none");
        JsonNode reverted = read(cto, created);
        assertThat(reverted.get("status").asText()).isEqualTo("created");
        assertThat(reverted.get("documentId").asText()).isEqualTo(filed.get("documentId").asText());
        assertThat(reverted.get("draft").isNull()).isTrue();
        assertThat(reverted.get("expiresAt").isNull()).isTrue();
        assertThat(reverted.get("version").asLong()).isGreaterThan(staleVersion);
        assertThat(codeOf(mvc.perform(put(reportUrl(cto, created) + "/draft").header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(draftBody(staleVersion, "[]")))
                .andExpect(status().isConflict()).andReturn())).isEqualTo("CONFIDENTIAL_REPORT_NOT_READY");
    }

    @Test
    @DisplayName("a report in the firm's own template writes its parts, once and per role, and is created in its file")
    void aReportInAnUploadedTemplate() throws Exception {
        firm("Template Report Firm", true);
        answerCvAndNarrative();
        model.answerWhenSystemContains(TEMPLATE_MAP, FIRM_TEMPLATE_READING);
        model.answerWhenSystemContains(TEMPLATE_PARTS, """
                {"parts":[
                  {"id":"t:custom.hobbies","text":"Sailing and the oud",
                   "sources":[{"from":"CV","quote":"Refinanced USD 1.2bn of group debt."}]},
                  {"id":"c0.r0:customReasonForLeaving","text":"Wants a group CFO seat",
                   "sources":[{"from":"CV","quote":"Group Finance Director, 2019 – Present"}]},
                  {"id":"t:custom.unasked","text":"Never asked","sources":[{"from":"CV","quote":"English (native)"}]}]}""");
        String templateId = publishedFirmTemplate();
        String cfo = mandate("Chief Financial Officer");
        JsonNode candidate = margotOn(cfo);
        String cvVersion = uploadCv(cfo, candidate, "Margot_CV.txt", CV.getBytes(StandardCharsets.UTF_8));

        mvc.perform(post(reportUrl(cfo, candidate)).header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"templateId":"%s","cvVersionId":"%s"}""".formatted(templateId, cvVersion)))
                .andExpect(status().isAccepted());
        JsonNode drafted = awaitDraft(cfo, candidate);

        assertThat(drafted.get("template").asText()).isEqualTo("uploaded");
        assertThat(drafted.get("templateName").asText()).isEqualTo("Firm report");
        assertThat(drafted.at("/draft/written").toString()).contains("Sailing and the oud").doesNotContain("Never");
        assertThat(drafted.at("/draft/career/0/written/0/value").asText()).isEqualTo("Wants a group CFO seat");
        assertThat(drafted.at("/draft/career/0/written/0/role").asInt()).isZero();
        assertThat(model.prompts()).filteredOn(prompt -> prompt.getSystemMessage().getText().contains(TEMPLATE_PARTS))
                .singleElement().satisfies(prompt -> assertThat(prompt.getUserMessage().getText())
                        .contains("Reason for leaving").contains("Harbourline Holdings").doesNotContain("123 4567"));

        JsonNode edited = body(mvc.perform(put(reportUrl(cfo, candidate) + "/draft").header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"version":%d,"fields":[],
                                 "written":[{"tag":"custom.hobbies","role":null,"value":"Sailing, and the oud"}]}"""
                                .formatted(drafted.get("version").asLong())))
                .andExpect(status().isOk()).andReturn());
        assertThat(edited.at("/draft/written/0/source").asText()).isEqualTo("you");
        assertThat(edited.at("/draft/career/0/written/0/value").asText()).isEqualTo("Wants a group CFO seat");

        JsonNode created = body(create(cfo, candidate, edited.get("version").asLong(), "[]")
                .andExpect(status().isOk()).andReturn());
        String body = documentXmlOf(cfo, candidate, reportDocumentOf(cfo, candidate));

        assertThat(created.get("status").asText()).isEqualTo("created");
        assertThat(body).contains("Margot Ellery").contains("Harbourline Holdings").contains("Sailing, and the oud")
                .contains("Wants a group CFO seat").doesNotContain("{{").doesNotContain("Firstname")
                .doesNotContain("xxx").doesNotContain("Company name").doesNotContain("Job title");
        assertThat(db.queryForObject("SELECT ai_wrote_template_parts FROM app_lm_confidential_report "
                + "WHERE project_id = ?::uuid", Boolean.class, cfo)).isTrue();
    }

    @Test
    @DisplayName("a report is never started in a draft template, and one whose template was deleted is not created")
    void anUnpublishedOrDeletedTemplateIsRefused() throws Exception {
        firm("Refused Template Firm", false);
        model.answerWhenSystemContains(TEMPLATE_MAP, FIRM_TEMPLATE_READING);
        String draftTemplate = body(mvc.perform(multipart("/api/v1/report-templates")
                        .file(new MockMultipartFile("file", "Firm.docx", "application/octet-stream",
                                FictionalReportTemplate.docx()))
                        .header("Authorization", bearer()))
                .andExpect(status().isCreated()).andReturn()).get("id").asText();
        String cfo = mandate("Chief Financial Officer");
        JsonNode candidate = margotOn(cfo);

        assertThat(codeOf(mvc.perform(post(reportUrl(cfo, candidate)).header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"templateId":"%s"}""".formatted(draftTemplate)))
                .andExpect(status().isConflict()).andReturn())).isEqualTo("CONFIDENTIAL_REPORT_TEMPLATE_UNAVAILABLE");

        String published = publishedFirmTemplate();
        mvc.perform(post(reportUrl(cfo, candidate)).header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"templateId":"%s"}""".formatted(published)))
                .andExpect(status().isAccepted());
        long version = awaitDraft(cfo, candidate).get("version").asLong();
        mvc.perform(delete("/api/v1/report-templates/" + published).header("Authorization", bearer()))
                .andExpect(status().isNoContent());

        assertThat(codeOf(create(cfo, candidate, version, "[]").andExpect(status().isConflict()).andReturn()))
                .isEqualTo("CONFIDENTIAL_REPORT_TEMPLATE_GONE");
    }

    @Test
    @DisplayName("a template changed since a draft was written refuses Create once, laying its parts over the draft")
    void aTemplateChangedSinceTheDraftRefreshesIt() throws Exception {
        firm("Changed Template Firm", true);
        answerCvAndNarrative();
        model.answerWhenSystemContains(TEMPLATE_MAP, FIRM_TEMPLATE_READING);
        model.answerWhenSystemContains(TEMPLATE_PARTS, """
                {"parts":[{"id":"t:custom.hobbies","text":"Sailing and the oud",
                  "sources":[{"from":"CV","quote":"Refinanced USD 1.2bn of group debt."}]}]}""");
        String templateId = publishedFirmTemplate();
        String cfo = mandate("Chief Financial Officer");
        JsonNode candidate = margotOn(cfo);
        assertThat(codeOf(mvc.perform(post(reportUrl(cfo, candidate)).header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"template\":\"uploaded\"}"))
                .andExpect(status().isBadRequest()).andReturn())).isEqualTo("VALIDATION_FAILED");
        mvc.perform(post(reportUrl(cfo, candidate)).header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"templateId":"%s"}""".formatted(templateId)))
                .andExpect(status().isAccepted());
        JsonNode drafted = awaitDraft(cfo, candidate);
        long templateVersion = body(mvc.perform(get("/api/v1/report-templates/" + templateId)
                .header("Authorization", bearer())).andReturn()).get("version").asLong();
        mvc.perform(put("/api/v1/report-templates/" + templateId + "/parts/part-6").header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"version":%d,"kind":"narrative","field":"custom","label":"Interests",
                                 "instruction":"The candidate's interests, in a few words.","ifEmpty":"blank"}"""
                                .formatted(templateVersion)))
                .andExpect(status().isOk());

        assertThat(codeOf(create(cfo, candidate, drafted.get("version").asLong(), "[]")
                .andExpect(status().isConflict()).andReturn())).isEqualTo("CONFIDENTIAL_REPORT_TEMPLATE_CHANGED");
        JsonNode refreshed = body(mvc.perform(get(reportUrl(cfo, candidate)).header("Authorization", bearer()))
                .andReturn());
        assertThat(refreshed.at("/draft/written").toString()).contains("Interests").doesNotContain("Hobbies")
                .doesNotContain("Sailing");

        mvc.perform(put(reportUrl(cfo, candidate) + "/draft").header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"version":%d,"fields":[],"written":[{"tag":"%s","role":null,"value":"Sailing"}]}"""
                                .formatted(refreshed.get("version").asLong(),
                                        refreshed.at("/draft/written/0/tag").asText())))
                .andExpect(status().isOk());
        long kept = body(mvc.perform(get(reportUrl(cfo, candidate)).header("Authorization", bearer()))
                .andReturn()).get("version").asLong();
        create(cfo, candidate, kept, "[]").andExpect(status().isOk());
        assertThat(documentXmlOf(cfo, candidate, reportDocumentOf(cfo, candidate))).contains("Sailing")
                .doesNotContain("{{");
    }

    /** The invented firm's template, uploaded, read by the stubbed model, its leftover examples removed, published. */
    private String publishedFirmTemplate() throws Exception {
        String id = body(mvc.perform(multipart("/api/v1/report-templates")
                        .file(new MockMultipartFile("file", "Firm.docx", "application/octet-stream",
                                FictionalReportTemplate.docx()))
                        .param("name", "Firm report")
                        .header("Authorization", bearer()))
                .andExpect(status().isCreated()).andReturn()).get("id").asText();
        AtomicReference<JsonNode> read = new AtomicReference<>();
        Awaitility.await().atMost(Duration.ofSeconds(20)).pollInterval(Duration.ofMillis(100)).until(() -> {
            read.set(body(mvc.perform(get("/api/v1/report-templates/" + id).header("Authorization", bearer()))
                    .andReturn()));
            return read.get().get("readStatus").asText().equals("read");
        });
        List<String> leftovers = read.get().get("leftovers").valueStream()
                .map(leftover -> "\"" + leftover.get("paragraph").asText() + "\"").toList();
        if (!leftovers.isEmpty()) {
            read.set(body(mvc.perform(put("/api/v1/report-templates/" + id + "/leftovers")
                            .header("Authorization", bearer()).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"version\":%d,\"paragraphs\":[%s],\"decision\":\"remove\"}".formatted(
                                    read.get().get("version").asLong(), String.join(",", leftovers))))
                    .andExpect(status().isOk()).andReturn()));
        }
        mvc.perform(post("/api/v1/report-templates/" + id + "/publish").header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":" + read.get().get("version").asLong() + "}"))
                .andExpect(status().isOk());
        return id;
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
        db.update("UPDATE app_lm_workspace SET ai_draft_assessments = ? WHERE id = ?::uuid", ai, workspaceId);
        admin = login(address);
    }

    /** A position under the test's one client, which its first call makes. */
    private String mandate(String positionTitle) throws Exception {
        if (clientId == null) {
            clientId = body(mvc.perform(post("/api/v1/clients").header("Authorization", bearer())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"customName":"Group Finance"}"""))
                    .andReturn()).get("id").asText();
        }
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
        return upload(projectId, candidate, fileName, "cv", content);
    }

    private String upload(String projectId, JsonNode candidate, String fileName, String category, byte[] content)
            throws Exception {
        return body(mvc.perform(multipart(documentsUrl(projectId, candidate))
                        .file(new MockMultipartFile("file", fileName, "application/octet-stream", content))
                        .param("category", category)
                        .header("Authorization", bearer()))
                .andExpect(status().isCreated())
                .andReturn()).at("/document/versions/0/id").asText();
    }

    private JsonNode uploaded(String projectId, JsonNode candidate, String fileName, String category,
                              byte[] content) throws Exception {
        return body(mvc.perform(multipart(documentsUrl(projectId, candidate))
                        .file(new MockMultipartFile("file", fileName, "application/octet-stream", content))
                        .param("category", category)
                        .header("Authorization", bearer()))
                .andExpect(status().isCreated())
                .andReturn()).get("document");
    }

    private byte[] pdfOf(String projectId, JsonNode candidate) throws Exception {
        return mvc.perform(get(reportUrl(projectId, candidate) + "/pdf").header("Authorization", bearer()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
    }

    private static String attachingBody(long version, String... documentIds) {
        return """
                {"version":%d,"fields":[],"attachments":[%s]}""".formatted(version, Stream.of(documentIds)
                .map(id -> "\"" + id + "\"").collect(Collectors.joining(",")));
    }

    private static List<String> idsOf(JsonNode ids) {
        return ids.valueStream().map(JsonNode::asText).toList();
    }

    private static String idOf(JsonNode document) {
        return document.get("id").asText();
    }

    private static List<String> bookmarksOf(PDDocument pdf) {
        List<String> titles = new ArrayList<>();
        for (PDOutlineItem item : pdf.getDocumentCatalog().getDocumentOutline().children()) {
            try {
                titles.add(item.getTitle() + ":" + pdf.getPages().indexOf(item.findDestinationPage(pdf)));
            } catch (IOException failure) {
                throw new IllegalStateException(failure);
            }
        }
        return titles;
    }

    private void everyRouteAnswers(String projectId, JsonNode candidate, String bearer, int expected)
            throws Exception {
        String url = reportUrl(projectId, candidate);
        List<MvcResult> answers = List.of(
                mvc.perform(get(url).header("Authorization", bearer)).andReturn(),
                mvc.perform(post(url).header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON).content("{}")).andReturn(),
                mvc.perform(put(url + "/draft").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(draftBody(0, "[]"))).andReturn(),
                mvc.perform(post(url + "/create").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(draftBody(0, "[]"))).andReturn(),
                mvc.perform(delete(url).header("Authorization", bearer)).andReturn(),
                mvc.perform(get(url + "/pdf").header("Authorization", bearer)).andReturn(),
                mvc.perform(post(url + "/preview").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(draftBody(0, "[]"))).andReturn());
        assertThat(answers).extracting(answer -> answer.getResponse().getStatus()).containsOnly(expected);
    }

    /** The discard a researcher presses while the worker is with the model. */
    private String discardCode(String projectId, JsonNode candidate) {
        try {
            return codeOf(mvc.perform(delete(reportUrl(projectId, candidate)).header("Authorization", bearer()))
                    .andReturn());
        } catch (Exception failure) {
            throw new IllegalStateException(failure);
        }
    }

    private void restrict(JsonNode candidate) {
        try {
            mvc.perform(put("/api/v1/candidates/" + candidate.get("personId").asText() + "/processing-restriction")
                            .header("Authorization", bearer()).contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"restricted":true,"reason":"Contests the accuracy of what we hold."}"""))
                    .andExpect(status().isOk());
        } catch (Exception failure) {
            throw new IllegalStateException(failure);
        }
    }

    /** As an instance that claimed the report and stopped, its claim the {@code claims}-th; then the tick comes. */
    private void stopBeating(JsonNode candidate, int claims) {
        db.update("""
                UPDATE app_lm_confidential_report
                   SET status = 'RUNNING', claim_token = gen_random_uuid(), claims = ?,
                       heartbeat_at = now() - interval '10 minutes'
                 WHERE candidate_id = ?::uuid""", claims, candidate.get("id").asText());
        worker.wake();
    }

    /** Started as the Assessment tab starts one: over the report as it was just read. */
    private ResultActions start(String projectId, JsonNode candidate, String cvVersionId) throws Exception {
        JsonNode version = read(projectId, candidate).get("version");
        return startOver(projectId, candidate, cvVersionId, version.isNull() ? null : version.asLong());
    }

    private ResultActions startOver(String projectId, JsonNode candidate, String cvVersionId, Long readVersion)
            throws Exception {
        return mvc.perform(post(reportUrl(projectId, candidate)).header("Authorization", bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content(cvVersionId == null ? """
                        {"version":%s}""".formatted(readVersion) : """
                        {"template":"standard","cvVersionId":"%s","version":%s}""".formatted(cvVersionId, readVersion)));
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
