package app.lightmove.api.candidate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.lightmove.api.ApolloUniverse;
import app.lightmove.api.FixtureJdbc;
import app.lightmove.api.FlowTestSupport;
import app.lightmove.api.IntegrationTest;
import app.lightmove.api.RecordingProfileEnricher;
import app.lightmove.api.StubChatModel;
import app.lightmove.api.candidate.constant.EnrichmentVendor;
import app.lightmove.api.candidate.model.CandidateCareerEntry;
import app.lightmove.api.candidate.model.CandidateEducationEntry;
import app.lightmove.api.candidate.model.EnrichedPhoto;
import app.lightmove.api.candidate.model.EnrichedProfile;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import tools.jackson.databind.JsonNode;

/**
 * A plugin capture is researched in place: the POST returns immediately with what the plugin read,
 * and the enrichment worker fills the row in behind it — here inline, because {@code @Async} work
 * runs on the calling thread in tests (see {@code SynchronousAuditWrites}).
 *
 * <p>What must hold: only an extension capture with a real profile URL spends a research call, a
 * provider failure costs the capture nothing, and research naming an employer files that company
 * into the mandate's universe with the person mapped to it. Once the research lands, the AI enrichment
 * worker runs — on {@link StubChatModel}, whose default reply binds to nothing.
 */
@IntegrationTest
class CandidateEnrichmentIntegrationTest extends FlowTestSupport {

    private static final byte[] PHOTO_BYTES = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0};

    private static final EnrichedProfile RESEARCH = new EnrichedProfile(
            "Group CFO", "Finance leader across GCC retail.", "Al Rawabi Dairy",
            "https://www.linkedin.com/company/alrawabi/", "https://media.example.com/alrawabi.png",
            "Dubai", "United Arab Emirates",
            List.of(new CandidateCareerEntry("Al Rawabi Dairy", "Group CFO", "2021 – Present", null)),
            List.of(new CandidateEducationEntry("AUC", "MBA, Finance", "2010 - 2012")),
            List.of("Financial Planning"), List.of("English", "Arabic"),
            new EnrichedPhoto(PHOTO_BYTES, "image/jpeg"), EnrichmentVendor.BRIGHTDATA);

    /** A model that volunteers a gender and a nationality it was never asked for: neither is kept (#1468). */
    private static final String AI_ENRICHMENT = """
            {"gender":"female","nationality":"Emirati","yearsExperience":14,"seniority":"N-1"}""";

    /** What only the assessment prompt is answered with, picked out by its system text. */
    private static final String DRAFTING_PROMPT = "drafting an assessment";

    private static final String SCORECARD_DRAFT = """
            {"scores":[{"id":"T1","evidence":"Ran group treasury at a listed dairy.","score":8,"sources":["P"]},
                       {"id":"T2","evidence":"Nothing on reporting in the profile.","score":null,"sources":["P"]},
                       {"id":"B1","evidence":"A note records her open to a move.","score":6,"sources":["N1"]}],
             "report":{"careerSummary":"A GCC finance leader.","coreValue":"Treasury depth.",
                       "concerns":"Reporting is unproven; probe it.","workingStyle":"Direct, a note records.",
                       "motivation":"Open to a move, a note records."},
             "reportSources":{"careerSummary":{"sources":["P"]},"coreValue":{"sources":["P"]},
                       "concerns":{"sources":["P"]},"workingStyle":{"sources":["N1"]},
                       "motivation":{"sources":["N1"]}}}""";

    /** Every new mandate is drafted from a template carrying competencies; a test wanting none clears them. */
    private static final String NO_COMPETENCIES = """
            {"technical":[],"behavioural":[]}""";

    private static final String COMPETENCIES = """
            {"technical":[{"name":"Treasury","weight":60},{"name":"Reporting","weight":40}],
             "behavioural":[{"name":"Leadership","weight":100}],"technicalShare":60}""";

    @Autowired private RecordingProfileEnricher enricher;
    @Autowired private StubChatModel model;
    @Autowired @FixtureJdbc JdbcTemplate db;

    private ApolloUniverse universe;
    private String adminToken;

    @BeforeEach
    void resetTheProvider() {
        enricher.clear();
        // Before as well as after: the model is the shared context's, and a class that ran earlier without
        // resetting it (the spreadsheet import's column mapping) left a prompt this suite asserts is absent.
        model.reset();
        // The employer resolution reads the Apollo universe, so this suite owns its contents.
        universe = new ApolloUniverse(db);
        universe.reset();
    }

    @AfterEach
    void resetTheModel() {
        model.reset();
    }

    @Test
    @DisplayName("an employer the universe carries maps the person to the full market row")
    void anEmployerTheUniverseCarriesMapsToTheMarketRow() throws Exception {
        String projectId = mandate("Apollo Employer Firm");
        universe.company("a42", "Al Rawabi Dairy").industry("food & beverages")
                .country("United Arab Emirates").city("Dubai").employees(1200)
                .linkedin("http://www.linkedin.com/company/alrawabi").insert();
        enricher.answerWith(RESEARCH);

        capture(projectId, "Sample Person", "sample-profile");

        JsonNode researched = firstCandidateOf(projectId);
        assertThat(researched.get("triageCompanyId").isNull()).isFalse();
        assertThat(researched.get("companyName").asText()).isEqualTo("Al Rawabi Dairy");

        JsonNode company = body(mvc.perform(get("/api/v1/projects/" + projectId + "/triage?status=inUniverse")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn()).get("companies").get(0);
        assertThat(company.get("apolloAccountId").asText()).isEqualTo("a42");
        assertThat(company.get("industry").asText()).isEqualTo("food & beverages");
        assertThat(company.get("numEmployees").asInt()).isEqualTo(1200);
        assertThat(company.get("source").asText()).isEqualTo("extension");
    }

    @Test
    @DisplayName("the Candidates page draws the position's company logo, and research's once the company and they are removed")
    void theCandidatesPageDrawsTheEmployerLogo() throws Exception {
        String projectId = mandate("Employer Logo Firm");
        enricher.answerWith(RESEARCH);
        capture(projectId, "Sample Person", "sample-profile");
        String companyId = firstCandidateOf(projectId).get("triageCompanyId").asText();
        db.update("UPDATE app_lm_project_triage_company SET logo_url = ? WHERE id = ?::uuid",
                "https://logos.example/filed.png", companyId);

        assertThat(poolRow().get("companyLogoUrl").asText()).isEqualTo("https://logos.example/filed.png");

        mvc.perform(delete(triageUrl(projectId) + "/" + companyId + "?expectedExecutives=1")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());

        JsonNode unmapped = poolRow();
        assertThat(unmapped.get("companyName").asText()).isEqualTo("Al Rawabi Dairy");
        assertThat(unmapped.get("companyLogoUrl").asText()).isEqualTo("https://media.example.com/alrawabi.png");
    }

    @Test
    @DisplayName("a plugin capture comes back researched, employer filed into the universe")
    void aPluginCaptureComesBackResearched() throws Exception {
        String projectId = mandate("Enriched Capture Firm");
        enricher.answerWith(RESEARCH);

        String candidateId = body(mvc.perform(post(candidatesUrl(projectId))
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Sample Person","source":"extension",
                                 "linkedinUrl":"https://www.linkedin.com/in/sample-profile",
                                 "sourceUrl":"https://www.linkedin.com/in/sample-profile"}"""))
                .andExpect(status().isCreated())
                .andReturn()).get("id").asText();

        assertThat(enricher.fetchedUrls())
                .containsExactly("https://www.linkedin.com/in/sample-profile");

        JsonNode researched = firstCandidateOf(projectId);
        assertThat(researched.get("title").asText()).isEqualTo("Group CFO");
        assertThat(researched.get("summary").asText()).isEqualTo("Finance leader across GCC retail.");
        assertThat(researched.get("locationCity").asText()).isEqualTo("Dubai");
        assertThat(researched.get("career")).hasSize(1);
        assertThat(researched.get("languages")).hasSize(2);
        assertThat(researched.get("education").get(0).get("school").asText()).isEqualTo("AUC");
        assertThat(researched.get("education").get(0).get("degree").asText()).isEqualTo("MBA, Finance");
        assertThat(researched.get("skills").get(0).asText()).isEqualTo("Financial Planning");
        assertThat(researched.get("enrichedAt").isNull()).isFalse();

        // Which provider answered is recorded, so the dataset's share of the work is countable.
        assertThat(db.queryForObject(
                "select p.enriched_by from app_lm_person p join app_lm_project_candidate c on c.person_id = p.id where c.id = ?::uuid",
                String.class, candidateId)).isEqualTo("BRIGHTDATA");

        // The employer went into the universe — logo and all — and the person is mapped at it.
        assertThat(researched.get("companyName").asText()).isEqualTo("Al Rawabi Dairy");
        assertThat(researched.get("triageCompanyId").isNull()).isFalse();
        JsonNode company = body(mvc.perform(get("/api/v1/projects/" + projectId + "/triage?status=inUniverse")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn()).get("companies").get(0);
        assertThat(company.get("companyName").asText()).isEqualTo("Al Rawabi Dairy");
        assertThat(company.get("source").asText()).isEqualTo("extension");
        assertThat(company.get("logoUrl").asText()).isEqualTo("https://media.example.com/alrawabi.png");

        // The downloaded photo is served back under its stored type.
        mvc.perform(get(candidatesUrl(projectId) + "/" + candidateId + "/photo")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(result -> assertThat(result.getResponse().getContentType())
                        .isEqualTo("image/jpeg"))
                .andExpect(result -> assertThat(result.getResponse().getContentAsByteArray())
                        .isEqualTo(PHOTO_BYTES));
    }

    @Test
    @DisplayName("an address corrected in the drawer is researched, and that research replaces the old person's")
    void aCorrectedAddressReplacesTheOldResearch() throws Exception {
        String projectId = mandate("Corrected Profile Firm");
        String candidateId = researchedCapture(projectId);
        enricher.clear();
        enricher.answerWith(new EnrichedProfile("Treasurer", null, null, null, null, null, null, List.of(),
                List.of(new CandidateEducationEntry("LBS", "MSc Finance", "2015")), List.of("Treasury"), List.of(),
                null, EnrichmentVendor.HARVESTAPI));

        correctAddress(projectId, candidateId, "https://www.linkedin.com/in/another-person");

        assertThat(enricher.fetchedUrls()).containsExactly("https://www.linkedin.com/in/another-person");
        JsonNode corrected = firstCandidateOf(projectId);
        assertThat(corrected.get("education").get(0).get("school").asText()).isEqualTo("LBS");
        assertThat(corrected.get("skills").get(0).asText()).isEqualTo("Treasury");
        // The old person's photo is gone with their research; the new profile had none.
        mvc.perform(get(candidatesUrl(projectId) + "/" + candidateId + "/photo")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("an address corrected to a profile research cannot read keeps everything it had")
    void aCorrectionResearchCannotReadLosesNothing() throws Exception {
        String projectId = mandate("Typo Profile Firm");
        String candidateId = researchedCapture(projectId);
        enricher.clear();

        correctAddress(projectId, candidateId, "https://www.linkedin.com/in/anothre-persno");

        JsonNode kept = firstCandidateOf(projectId);
        assertThat(kept.get("education").get(0).get("school").asText()).isEqualTo("AUC");
        assertThat(kept.get("enrichedAt").isNull()).isFalse();
        mvc.perform(get(candidatesUrl(projectId) + "/" + candidateId + "/photo")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
    }

    private String researchedCapture(String projectId) throws Exception {
        enricher.answerWith(RESEARCH);
        return body(mvc.perform(post(candidatesUrl(projectId))
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Sample Person","source":"extension",
                                 "linkedinUrl":"https://www.linkedin.com/in/sample-profile",
                                 "sourceUrl":"https://www.linkedin.com/in/sample-profile"}"""))
                .andExpect(status().isCreated())
                .andReturn()).get("id").asText();
    }

    private void correctAddress(String projectId, String candidateId, String linkedinUrl) throws Exception {
        mvc.perform(put(candidatesUrl(projectId) + "/" + candidateId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Sample Person","linkedinUrl":"%s"}""".formatted(linkedinUrl)))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("research mapping someone at an already-held company clears its no-executive-found flag too")
    void researchMappingClearsNoExecutiveFoundOnAnAlreadyHeldCompany() throws Exception {
        String projectId = mandate("Already Flagged Employer Firm");
        universe.company("a42", "Al Rawabi Dairy").industry("food & beverages")
                .country("United Arab Emirates").city("Dubai").employees(1200)
                .linkedin("http://www.linkedin.com/company/alrawabi").insert();
        enricher.answerWith(RESEARCH);

        // The mandate already holds this company, having looked and found nobody there — exactly the
        // state `requireCompanyOfProject` clears on a hand-typed mapping. This path is a *researched*
        // one instead: the enrichment worker resolves the employer through `captureFromResearch`, not
        // through `requireCompanyOfProject`, so the two mapping doors must clear it independently.
        String triageCompanyId = body(mvc.perform(post(triageUrl(projectId))
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"apolloAccountId":"a42"}"""))
                .andExpect(status().isCreated())
                .andReturn()).get("id").asText();
        mvc.perform(patch(triageUrl(projectId) + "/" + triageCompanyId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"noExecutiveFound":true}"""))
                .andExpect(jsonPath("$.noExecutiveFound").value(true));

        capture(projectId, "Sample Person", "sample-profile");

        // The same row: research resolved to the company already held, not a second one.
        JsonNode researched = firstCandidateOf(projectId);
        assertThat(researched.get("triageCompanyId").asText()).isEqualTo(triageCompanyId);
        mvc.perform(get(triageUrl(projectId) + "?status=inUniverse")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(jsonPath("$.companies[0].id").value(triageCompanyId))
                .andExpect(jsonPath("$.companies[0].noExecutiveFound").value(false));
    }

    @Test
    @DisplayName("a second capture at the same employer reuses the company row")
    void aSecondCaptureReusesTheEmployerRow() throws Exception {
        String projectId = mandate("Shared Employer Firm");
        enricher.answerWith(RESEARCH);

        capture(projectId, "Sample Person", "sample-profile");
        capture(projectId, "Second Person", "second-profile");

        JsonNode companies = body(mvc.perform(get("/api/v1/projects/" + projectId + "/triage?status=inUniverse")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn()).get("companies");
        assertThat(companies).hasSize(1);
    }

    /** Two market rows share the name, so only the first position's LinkedIn page can pick a42. */
    @Test
    @DisplayName("a capture of someone researched for another position is filed under that employer, unresearched")
    void aCaptureOfSomeoneAlreadyResearchedIsFiledUnderTheirEmployer() throws Exception {
        String first = mandate("Known Employer Firm");
        String second = mandateInSameWorkspace("Head of Credit Risk");
        universe.company("a42", "Al Rawabi Dairy").linkedin("http://www.linkedin.com/company/alrawabi").insert();
        universe.company("a43", "Al Rawabi Dairy").linkedin("http://www.linkedin.com/company/alrawabi-ksa").insert();
        enricher.answerWith(RESEARCH);

        capture(first, "Sample Person", "sample-profile");
        capture(second, "Sample Person", "sample-profile");

        assertThat(enricher.fetchedUrls()).hasSize(1);
        JsonNode onSecond = firstCandidateOf(second);
        assertThat(onSecond.get("companyName").asText()).isEqualTo("Al Rawabi Dairy");
        mvc.perform(get(triageUrl(second) + "?status=inUniverse")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(jsonPath("$.companies.length()").value(1))
                .andExpect(jsonPath("$.companies[0].id").value(onSecond.get("triageCompanyId").asText()))
                .andExpect(jsonPath("$.companies[0].apolloAccountId").value("a42"));
    }

    @Test
    @DisplayName("undoing a capture takes the company its research filed")
    void undoingACaptureTakesTheCompanyItFiled() throws Exception {
        String projectId = mandate("Undo Filed Firm");
        enricher.answerWith(RESEARCH);
        String candidateId = capture(projectId, "Sample Person", "sample-profile");
        String companyId = firstCandidateOf(projectId).get("triageCompanyId").asText();

        undoCapture(projectId, candidateId);

        assertThat(companiesInUniverse(projectId)).isEmpty();
        assertThat(db.queryForObject("""
                select metadata ->> 'triageCompanyId' from app_lm_audit_event
                where event_type = 'TRIAGE_COMPANY_REMOVED' and target_id = ?""", String.class, projectId))
                .isEqualTo(companyId);
        assertThat(db.queryForObject("""
                select metadata ->> 'companyRemoved' from app_lm_audit_event
                where event_type = 'CANDIDATE_REMOVED' and target_id = ?""", String.class, projectId))
                .isEqualTo("true");
    }

    @Test
    @DisplayName("research maps the person to the company the position holds for that LinkedIn page, whatever it is called")
    void researchMapsToTheCompanyHeldForItsPage() throws Exception {
        String projectId = mandate("Held Page Firm");
        // The market does not carry it, so the consultant's capture is a hand-shaped row under the page's own name.
        String heldId = body(mvc.perform(post(triageUrl(projectId) + "/capture")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"companyName":"Rawabi","source":"extension",
                                 "companyLinkedinUrl":"https://www.linkedin.com/company/alrawabi/"}"""))
                .andExpect(status().isCreated())
                .andReturn()).get("id").asText();
        enricher.answerWith(RESEARCH);

        capture(projectId, "Sample Person", "sample-profile");

        // Research spells the employer "Al Rawabi Dairy"; a second company under that name used to take the person.
        assertThat(companiesInUniverse(projectId)).hasSize(1);
        assertThat(firstCandidateOf(projectId).get("triageCompanyId").asText()).isEqualTo(heldId);
    }

    @Test
    @DisplayName("a capture at LinkedIn's member-id address takes the vanity address research names")
    void aMemberIdCaptureTakesTheVanityAddress() throws Exception {
        String projectId = mandate("Member Id Firm");
        enricher.answerWith(RESEARCH.withPublicProfileUrl("https://www.linkedin.com/in/sample-profile/"));

        String candidateId = capture(projectId, "Sample Person", "ACoAAB1234567890abcdefGHIJ");

        // Found at the address every later visit to their profile uses, and never filed a second time from it.
        mvc.perform(get(candidatesUrl(projectId) + "/held")
                        .param("linkedinUrl", "https://www.linkedin.com/in/sample-profile/")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.candidate.id").value(candidateId));
        mvc.perform(post(candidatesUrl(projectId))
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Sample Person","source":"extension",
                                 "linkedinUrl":"https://www.linkedin.com/in/sample-profile/"}"""))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CANDIDATE_ALREADY_MAPPED"));
    }

    @Test
    @DisplayName("a member-id capture whose research names a suppressed profile is erased, and none of the research kept")
    void aMemberIdCaptureOfASuppressedProfileIsErased() throws Exception {
        String projectId = mandate("Member Id Suppressed Firm");
        mvc.perform(post("/api/v1/workspace/suppressions")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"linkedinUrl":"https://www.linkedin.com/in/sample-profile","reason":"objected"}"""))
                .andExpect(status().isCreated());
        enricher.answerWith(RESEARCH.withPublicProfileUrl("https://www.linkedin.com/in/sample-profile/"));

        String candidateId = capture(projectId, "Sample Person", "ACoAAB1234567890abcdefGHIJ");

        assertThat(db.queryForObject("""
                select count(*) from app_lm_person where workspace_id =
                    (select workspace_id from app_lm_project where id = ?::uuid)""", Integer.class, projectId)).isZero();
        assertThat(db.queryForObject("select count(*) from app_lm_project_candidate where id = ?::uuid",
                Integer.class, candidateId)).isZero();
        assertThat(companiesInUniverse(projectId)).isEmpty();
        assertThat(db.queryForList("""
                select a.metadata->>'reason' from app_lm_audit_event a
                join app_lm_project p on p.workspace_id = a.workspace_id
                where p.id = ?::uuid and a.event_type = 'PERSON_ERASED'""", String.class, projectId))
                .containsExactly("suppressed-profile");
        // The member id is listed beside the vanity profile, so the next capture at it is refused at the door.
        mvc.perform(post(candidatesUrl(projectId))
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Sample Person","source":"extension",
                                 "linkedinUrl":"https://www.linkedin.com/in/ACoAAB1234567890abcdefGHIJ"}"""))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PERSON_SUPPRESSED"));
    }

    @Test
    @DisplayName("a member-id capture of someone already on file only takes back the new mapping, and says why")
    void aMemberIdCaptureOfSomeoneHeldKeepsThem() throws Exception {
        String earlier = mandate("Member Id Held Person Firm");
        String earlierId = body(mvc.perform(post(candidatesUrl(earlier))
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Sample Person",
                                 "linkedinUrl":"https://www.linkedin.com/in/ACoAAB1234567890abcdefGHIJ"}"""))
                .andExpect(status().isCreated())
                .andReturn()).get("id").asText();
        mvc.perform(delete(candidatesUrl(earlier) + "/" + earlierId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());
        mvc.perform(post("/api/v1/workspace/suppressions")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"linkedinUrl":"https://www.linkedin.com/in/sample-profile"}"""))
                .andExpect(status().isCreated());
        String projectId = mandateInSameWorkspace("Chief Operating Officer");
        enricher.answerWith(RESEARCH.withPublicProfileUrl("https://www.linkedin.com/in/sample-profile/"));

        // On no position and never researched: a guess at "founded by this capture" would have erased them.
        String candidateId = capture(projectId, "Sample Person", "ACoAAB1234567890abcdefGHIJ");

        assertThat(db.queryForObject("select count(*) from app_lm_project_candidate where id = ?::uuid",
                Integer.class, candidateId)).isZero();
        assertThat(db.queryForList("""
                select p.full_name from app_lm_person p
                where p.workspace_id = (select workspace_id from app_lm_project where id = ?::uuid)""",
                String.class, projectId)).containsExactly("Sample Person");
        assertThat(db.queryForList("""
                select a.event_type || ':' || coalesce(a.metadata->>'reason', '') from app_lm_audit_event a
                join app_lm_project p on p.workspace_id = a.workspace_id
                where p.id = ?::uuid and a.event_type in ('CANDIDATE_REMOVED', 'PERSON_ERASED')
                  and a.actor_user_id is null""", String.class, projectId))
                .containsExactly("CANDIDATE_REMOVED:suppressed-profile");
    }

    @Test
    @DisplayName("a member-id capture keeps its address when the vanity profile is already somebody else's")
    void aMemberIdCaptureLeavesAHeldVanityAlone() throws Exception {
        String projectId = mandate("Member Id Held Firm");
        enricher.answerWith(RESEARCH);
        capture(projectId, "Sample Person", "sample-profile");
        String otherPosition = mandateInSameWorkspace("Chief Operating Officer");
        enricher.answerWith(RESEARCH.withPublicProfileUrl("https://www.linkedin.com/in/sample-profile/"));

        String candidateId = capture(otherPosition, "Sample Person", "ACoAAB1234567890abcdefGHIJ");

        // Two people of the workspace now name one profile: the merge tool folds them, research never steals a key.
        assertThat(body(mvc.perform(get(candidatesUrl(otherPosition) + "/" + candidateId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn()).get("linkedinUrl").asText()).containsIgnoringCase("/in/ACoAAB1234567890abcdefGHIJ");
    }

    @Test
    @DisplayName("undoing a capture keeps a company the position already held")
    void undoingACaptureKeepsACompanyThePositionAlreadyHeld() throws Exception {
        String projectId = mandate("Undo Held Firm");
        universe.company("a42", "Al Rawabi Dairy").linkedin("http://www.linkedin.com/company/alrawabi").insert();
        mvc.perform(post(triageUrl(projectId))
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"apolloAccountId":"a42"}"""))
                .andExpect(status().isCreated());
        enricher.answerWith(RESEARCH);
        String candidateId = capture(projectId, "Sample Person", "sample-profile");

        undoCapture(projectId, candidateId);

        assertThat(companiesInUniverse(projectId)).hasSize(1);
    }

    @Test
    @DisplayName("undoing a capture keeps its company while someone else is at it, and still removes the person")
    void undoingACaptureKeepsTheCompanyWhileSomeoneElseIsThere() throws Exception {
        String projectId = mandate("Undo Shared Firm");
        enricher.answerWith(RESEARCH);
        String firstId = capture(projectId, "Sample Person", "sample-profile");
        capture(projectId, "Second Person", "second-profile");

        undoCapture(projectId, firstId);

        assertThat(companiesInUniverse(projectId)).hasSize(1);
        JsonNode remaining = firstCandidateOf(projectId);
        assertThat(remaining.get("fullName").asText()).isEqualTo("Second Person");
        assertThat(remaining.get("triageCompanyId").asText()).isEqualTo(companiesInUniverse(projectId).get(0)
                .get("id").asText());
    }

    @Test
    @DisplayName("undoing a capture keeps its company once someone has written a note on it")
    void undoingACaptureKeepsACompanyWithANote() throws Exception {
        String projectId = mandate("Undo Noted Firm");
        enricher.answerWith(RESEARCH);
        String candidateId = capture(projectId, "Sample Person", "sample-profile");
        String companyId = firstCandidateOf(projectId).get("triageCompanyId").asText();
        mvc.perform(post(triageUrl(projectId) + "/" + companyId + "/notes")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"kind":"general","body":"Worth a second look"}"""))
                .andExpect(status().isCreated());

        undoCapture(projectId, candidateId);

        assertThat(companiesInUniverse(projectId)).hasSize(1);
    }

    @Test
    @DisplayName("undoing a capture of someone already known takes the company filed on this position alone")
    void undoingACaptureOfSomeoneKnownTakesTheCompanyFiledHere() throws Exception {
        String first = mandate("Undo Known Firm");
        String second = mandateInSameWorkspace("Head of Credit Risk");
        universe.company("a42", "Al Rawabi Dairy").linkedin("http://www.linkedin.com/company/alrawabi").insert();
        enricher.answerWith(RESEARCH);
        capture(first, "Sample Person", "sample-profile");
        String onSecond = capture(second, "Sample Person", "sample-profile");

        undoCapture(second, onSecond);

        assertThat(companiesInUniverse(second)).isEmpty();
        assertThat(companiesInUniverse(first)).hasSize(1);
        assertThat(firstCandidateOf(first).get("triageCompanyId").isNull()).isFalse();
    }

    @Test
    @DisplayName("undoing a capture keeps a company the consultant added themselves after research filed it")
    void undoingACaptureKeepsACompanyAddedSinceOnPurpose() throws Exception {
        String projectId = mandate("Undo Chosen Firm");
        universe.company("a42", "Al Rawabi Dairy").linkedin("http://www.linkedin.com/company/alrawabi").insert();
        enricher.answerWith(RESEARCH);
        String candidateId = capture(projectId, "Sample Person", "sample-profile");
        mvc.perform(post(triageUrl(projectId))
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"apolloAccountId":"a42"}"""))
                .andExpect(status().isCreated());

        undoCapture(projectId, candidateId);

        assertThat(companiesInUniverse(projectId)).hasSize(1);
    }

    @Test
    @DisplayName("undoing a capture keeps a company moved since, even back to In universe")
    void undoingACaptureKeepsACompanyMovedSince() throws Exception {
        String projectId = mandate("Undo Moved Firm");
        enricher.answerWith(RESEARCH);
        String candidateId = capture(projectId, "Sample Person", "sample-profile");
        String companyId = firstCandidateOf(projectId).get("triageCompanyId").asText();
        for (String stage : List.of("shortlisted", "inUniverse")) {
            mvc.perform(patch(triageUrl(projectId) + "/" + companyId)
                            .header("Authorization", "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"status\":\"" + stage + "\"}"))
                    .andExpect(status().isOk());
        }

        undoCapture(projectId, candidateId);

        assertThat(companiesInUniverse(projectId)).hasSize(1);
    }

    @Test
    @DisplayName("removing a captured person without the flag keeps the company filed for them")
    void removingACapturedPersonPlainlyKeepsTheirCompany() throws Exception {
        String projectId = mandate("Plain Removal Firm");
        enricher.answerWith(RESEARCH);
        String candidateId = capture(projectId, "Sample Person", "sample-profile");

        mvc.perform(delete(candidatesUrl(projectId) + "/" + candidateId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());

        assertThat(companiesInUniverse(projectId)).hasSize(1);
    }

    @Test
    @DisplayName("a capture of someone whose research named no employer stays unmapped on every position")
    void aCaptureOfSomeoneResearchedWithoutAnEmployerStaysUnmapped() throws Exception {
        String first = mandate("Employerless Known Firm");
        String second = mandateInSameWorkspace("Head of Credit Risk");
        enricher.answerWith(new EnrichedProfile("Advisor", null, null, null, null, null, null,
                List.of(new CandidateCareerEntry("Somewhere", "Advisor", "2020 –", null)),
                null, null, null, null, EnrichmentVendor.HARVESTAPI));

        capture(first, "Sample Person", "sample-profile");
        capture(second, "Sample Person", "sample-profile");

        assertThat(firstCandidateOf(second).get("triageCompanyId").isNull()).isTrue();
        mvc.perform(get(triageUrl(second) + "?status=inUniverse")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(jsonPath("$.companies.length()").value(0));
    }

    @Test
    @DisplayName("only an extension capture with a real profile URL spends a research call")
    void onlyARealProfileCaptureIsSpentOn() throws Exception {
        String projectId = mandate("Unspent Research Firm");
        enricher.answerWith(RESEARCH);

        // A manual add, however good its URL, is a researcher typing what they already know.
        mvc.perform(post(candidatesUrl(projectId))
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Typed Person",
                                 "linkedinUrl":"https://www.linkedin.com/in/typed-person"}"""))
                .andExpect(status().isCreated());

        // An extension capture without a URL has nothing to research.
        mvc.perform(post(candidatesUrl(projectId))
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Urlless Person","source":"extension"}"""))
                .andExpect(status().isCreated());

        // A URL that is not a linkedin.com profile page is not worth a billed call.
        mvc.perform(post(candidatesUrl(projectId))
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Elsewhere Person","source":"extension",
                                 "linkedinUrl":"https://example.com/in/elsewhere"}"""))
                .andExpect(status().isCreated());

        assertThat(enricher.fetchedUrls()).isEmpty();
    }

    @Test
    @DisplayName("a provider failure costs the capture nothing")
    void aProviderFailureCostsTheCaptureNothing() throws Exception {
        String projectId = mandate("Failed Research Firm");
        enricher.failWith(new IllegalStateException("The provider is having a bad minute"));

        capture(projectId, "Sample Person", "sample-profile");

        JsonNode captured = firstCandidateOf(projectId);
        assertThat(captured.get("fullName").asText()).isEqualTo("Sample Person");
        assertThat(captured.get("title").isNull()).isTrue();
        assertThat(captured.get("career")).isEmpty();
        assertThat(captured.get("education")).isEmpty();
        assertThat(captured.get("skills")).isEmpty();
        assertThat(captured.get("enrichedAt").isNull()).isTrue();
    }

    @Test
    @DisplayName("research naming no employer leaves the person unmapped, and no photo means 404")
    void researchWithoutAnEmployerLeavesThePersonUnmapped() throws Exception {
        String projectId = mandate("Employerless Research Firm");
        enricher.answerWith(new EnrichedProfile("Advisor", null, null, null, null, null, null,
                List.of(new CandidateCareerEntry("Somewhere", "Advisor", "2020 –", null)),
                null, null, null, null, EnrichmentVendor.HARVESTAPI));

        String candidateId = capture(projectId, "Sample Person", "sample-profile");

        JsonNode researched = firstCandidateOf(projectId);
        assertThat(researched.get("triageCompanyId").isNull()).isTrue();
        assertThat(researched.get("title").asText()).isEqualTo("Advisor");

        mvc.perform(get(candidatesUrl(projectId) + "/" + candidateId + "/photo")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("after research lands, the missing background is inferred and flagged AI")
    void researchIsFollowedByAnInferredBackground() throws Exception {
        String projectId = mandate("Inferred Background Firm");
        enricher.answerWith(RESEARCH);
        model.answerWith(AI_ENRICHMENT);

        capture(projectId, "Sample Person", "sample-profile");

        JsonNode researched = firstCandidateOf(projectId);
        assertNoBackground(researched);
        assertThat(researched.get("yearsExperience").asInt()).isEqualTo(14);
        assertThat(researched.get("seniority").asText()).isEqualTo("N-1");
        assertThat(researched.get("aiInferredFields")).extracting(JsonNode::asText)
                .containsExactlyInAnyOrder("yearsExperience", "seniority");
        assertThat(model.prompts()).as("one background call, and no nationality one").hasSize(1);
        assertThat(model.lastPrompt().getUserMessage().getText()).contains("Group CFO at Al Rawabi Dairy");
        assertThat(db.queryForMap("select metadata ->> 'scope' as scope, metadata ->> 'trigger' as trigger "
                        + "from app_lm_audit_event where event_type = 'CANDIDATE_AI_ENRICH_REQUESTED' and target_id = ?",
                projectId)).as("an automatic run sends notes and documents too, so it is audited as a press is")
                .containsEntry("scope", "BACKGROUND").containsEntry("trigger", "CAPTURE");
    }

    @Test
    @DisplayName("years of experience already on the row are kept, and only the rest is inferred")
    void experienceAlreadyOnTheRowIsKept() throws Exception {
        String projectId = mandate("Kept Experience Firm");
        enricher.answerWith(RESEARCH);
        model.answerWith(AI_ENRICHMENT);

        captureWith(projectId, "\"yearsExperience\":20");

        JsonNode researched = firstCandidateOf(projectId);
        assertThat(researched.get("yearsExperience").asInt()).isEqualTo(20);
        assertThat(researched.get("aiInferredFields")).extracting(JsonNode::asText).containsExactly("seniority");
    }

    @Test
    @DisplayName("a capture with nothing missing asks the model nothing, competencies or not: the assessment waits")
    void nothingToDoAsksTheModelNothing() throws Exception {
        String projectId = mandate("Full Background Firm");
        competencies(projectId, COMPETENCIES);
        enricher.answerWith(RESEARCH);
        model.answerWith(AI_ENRICHMENT);

        captureWith(projectId, "\"yearsExperience\":20,\"seniority\":\"C-Suite\"");

        JsonNode researched = firstCandidateOf(projectId);
        assertNoBackground(researched);
        assertThat(researched.get("aiInferredFields")).isEmpty();
        assertThat(model.prompts()).isEmpty();
    }

    @Test
    @DisplayName("a capture leaves the assessment to Assess with AI, which weighs it as a consultant's and scores no "
            + "behaviour without a note or a call")
    void aCaptureLeavesTheAssessmentToTheButton() throws Exception {
        String projectId = mandate("Assessed Capture Firm");
        competencies(projectId, COMPETENCIES);
        enricher.answerWith(RESEARCH);
        model.answerWith(AI_ENRICHMENT);
        model.answerWhenSystemContains(DRAFTING_PROMPT, SCORECARD_DRAFT);

        String candidateId = capture(projectId, "Sample Person", "sample-profile");

        assertThat(scorecardOf(projectId, candidateId).get("aiDraftedAt").isNull()).isTrue();
        assertThat(model.prompts()).noneSatisfy(prompt ->
                assertThat(prompt.getSystemMessage().getText()).contains(DRAFTING_PROMPT));

        JsonNode scorecard = body(mvc.perform(post(candidatesUrl(projectId) + "/" + candidateId + "/assessment/ai")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn());
        assertThat(scorecard.get("status").asText()).isEqualTo("draft");
        assertThat(scorecard.get("overall").asInt()).as("8 of 10 on 36 points, in whole points").isEqualTo(29);
        JsonNode treasury = scorecard.get("panels").get(0).get("criteria").get(0);
        assertThat(treasury.get("score").asInt()).isEqualTo(8);
        assertThat(treasury.get("evidence").asText()).isEqualTo("Ran group treasury at a listed dairy.");
        assertThat(treasury.get("aiDrafted").asBoolean()).isTrue();
        assertThat(treasury.get("sources")).singleElement().satisfies(source -> {
            assertThat(source.get("kind").asText()).isEqualTo("profile");
            assertThat(source.get("label").asText()).isEqualTo("LinkedIn profile");
        });
        JsonNode reporting = scorecard.get("panels").get(0).get("criteria").get(1);
        assertThat(reporting.get("score").isNull()).isTrue();
        assertThat(reporting.get("evidence").asText()).isEqualTo("Nothing on reporting in the profile.");
        JsonNode leadership = scorecard.get("panels").get(1).get("criteria").get(0);
        assertThat(leadership.get("score").isNull()).as("no note or call is on file").isTrue();
        assertThat(leadership.get("insufficientEvidence").asBoolean()).isTrue();
        assertThat(leadership.get("aiDrafted").asBoolean()).isFalse();
        assertThat(model.prompts()).filteredOn(prompt -> prompt.getSystemMessage().getText().contains(DRAFTING_PROMPT))
                .singleElement().satisfies(prompt -> assertThat(prompt.getUserMessage().getText())
                        .doesNotContain("[behavioural, weight 100] Leadership"));
        assertThat(scorecard.get("report").get("concerns").asText()).isEqualTo("Reporting is unproven; probe it.");
        assertThat(scorecard.get("report").get("motivation").isNull()).isTrue();
        assertThat(scorecard.get("reportAiDrafted")).extracting(JsonNode::asText)
                .containsExactlyInAnyOrder("careerSummary", "coreValue", "concerns");
        assertThat(scorecard.get("reportEvidence").get("motivation").get("insufficientEvidence").asBoolean()).isTrue();
        assertThat(scorecard.get("reportEvidence").get("careerSummary").get("sources")).hasSize(1);
        assertThat(scorecard.get("aiDraftedAt").isNull()).isFalse();
        // The candidate read is also a client's read, so the assessment never rides on it.
        assertThat(firstCandidateOf(projectId).has("aiAssessment")).isFalse();
    }

    @Test
    @DisplayName("Suggest with AI fills the background from the profile and the notes, never sending contacts or pay")
    void suggestWithAiFillsTheBackground() throws Exception {
        String projectId = mandate("Background Button Firm");
        model.answerWith(AI_ENRICHMENT);
        String candidateId = handAdded(projectId);
        assertThat(model.lastPrompt()).isNull();

        JsonNode filled = body(mvc.perform(post(candidatesUrl(projectId) + "/" + candidateId + "/background/ai")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn());

        assertNoBackground(filled);
        assertThat(filled.get("aiInferredFields")).hasSize(2);
        assertThat(model.prompts()).hasSize(1).allSatisfy(sent ->
                assertThat(sent.getUserMessage().getText()).contains("Hand Typed", "Group CFO",
                                "Met in Riyadh, open to a move", "[email removed]", "[phone removed]")
                        .doesNotContain("hand.typed@example.com", "555", "987654"));
        assertThat(usedUnits(projectId)).as("one press is one use towards fair use").containsExactly(1);

        model.reset();
        mvc.perform(post(candidatesUrl(projectId) + "/" + candidateId + "/background/ai")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        assertThat(model.prompts()).as("nothing left to propose asks nothing and spends nothing").isEmpty();
        assertThat(usedUnits(projectId)).containsExactly(1);
    }

    @Test
    @DisplayName("with the workspace's AI switches off, Suggest with AI still proposes years and seniority, Assess is refused")
    void switchedOffDraftingIsRefused() throws Exception {
        String projectId = mandateWithAiOff("Switched Off Firm");
        competencies(projectId, COMPETENCIES);
        model.answerWith(AI_ENRICHMENT);
        String candidateId = handAdded(projectId);

        JsonNode filled = body(mvc.perform(post(candidatesUrl(projectId) + "/" + candidateId + "/background/ai")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn());

        assertNoBackground(filled);
        assertThat(filled.get("aiInferredFields")).extracting(JsonNode::asText)
                .containsExactlyInAnyOrder("yearsExperience", "seniority");
        assertThat(model.prompts()).hasSize(1);

        model.reset();
        String refused = codeOf(mvc.perform(post(candidatesUrl(projectId) + "/" + candidateId + "/assessment/ai")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isConflict())
                .andReturn());
        assertThat(refused).isEqualTo("AI_ASSESSMENT_DISABLED");
        assertThat(model.prompts()).isEmpty();
    }

    @Test
    @DisplayName("Assess with AI reads the notes and the CV, drafts what a consultant left open and keeps what they scored")
    void assessWithAiNeverOverwritesAConsultant() throws Exception {
        String projectId = mandate("Assessment Button Firm");
        competencies(projectId, COMPETENCIES);
        model.answerWhenSystemContains(DRAFTING_PROMPT, SCORECARD_DRAFT);
        String candidateId = handAdded(projectId);
        mvc.perform(multipart(candidatesUrl(projectId) + "/" + candidateId + "/documents")
                        .file(new MockMultipartFile("file", "Hand Typed CV.txt", "text/plain",
                                "Led the 2019 IPO of Gulf Dairy. Referee: calm under board pressure. Mobile 050 555 0199."
                                        .getBytes(StandardCharsets.UTF_8)))
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isCreated());
        mvc.perform(put(candidatesUrl(projectId) + "/" + candidateId + "/assessment")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"version":null,"markReviewed":false,
                                 "scores":[{"panel":"technical","name":"Treasury","score":3,"evidence":"Referee doubts"}],
                                 "report":{"careerSummary":"My own words."}}"""))
                .andExpect(status().isOk());

        JsonNode drafted = body(mvc.perform(post(candidatesUrl(projectId) + "/" + candidateId + "/assessment/ai")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn());

        JsonNode treasury = drafted.get("panels").get(0).get("criteria").get(0);
        assertThat(treasury.get("score").asInt()).isEqualTo(3);
        assertThat(treasury.get("evidence").asText()).isEqualTo("Referee doubts");
        assertThat(treasury.get("aiDrafted").asBoolean()).isFalse();
        JsonNode leadership = drafted.get("panels").get(1).get("criteria").get(0);
        assertThat(leadership.get("score").asInt()).isEqualTo(6);
        assertThat(leadership.get("aiDrafted").asBoolean()).isTrue();
        assertThat(leadership.get("sources")).singleElement().satisfies(source -> {
            assertThat(source.get("kind").asText()).isEqualTo("note");
            assertThat(source.get("label").asText()).startsWith("Note");
            assertThat(source.get("refId").isNull()).isFalse();
            assertThat(source.get("at").isNull()).isFalse();
        });
        assertThat(drafted.get("reportEvidence").get("workingStyle").get("sources").get(0).get("kind").asText())
                .isEqualTo("note");
        assertThat(drafted.get("report").get("careerSummary").asText()).isEqualTo("My own words.");
        assertThat(drafted.get("reportAiDrafted")).extracting(JsonNode::asText).doesNotContain("careerSummary");
        assertThat(model.lastPrompt().getUserMessage().getText()).contains("T1 [technical, weight 60] Treasury",
                        "- N1 [", "Met in Riyadh, open to a move", "=== D1 · CV: Hand Typed CV ===",
                        "Referee: calm under board pressure", "Mobile [phone removed]")
                .doesNotContain("hand.typed@example.com", "987654", "050 555 0199");
        assertThat(usedUnits(projectId)).containsExactly(1);

        String noteId = leadership.get("sources").get(0).get("refId").asText();
        String authorId = db.queryForObject("SELECT author_user_id::text FROM app_lm_person_note WHERE id = ?::uuid",
                String.class, noteId);
        String author = db.queryForObject("SELECT full_name FROM app_lm_user WHERE id = ?::uuid", String.class,
                authorId);
        assertThat(leadership.get("sources").get(0).get("label").asText()).isEqualTo("Note · " + author);
        assertThat(model.lastPrompt().getUserMessage().getText()).doesNotContain(author);
        String stored = db.queryForObject("""
                SELECT scores::text || report::text FROM app_lm_candidate_scorecard WHERE candidate_id = ?::uuid""",
                String.class, candidateId);
        assertThat(stored).as("a source stores what it points at, never whose it is").contains(noteId)
                .doesNotContain(author).doesNotContain("\"label\"");

        db.update("UPDATE app_lm_user SET full_name = 'Renamed Colleague' WHERE id = ?::uuid", authorId);
        try {
            JsonNode reread = body(mvc.perform(get(candidatesUrl(projectId) + "/" + candidateId + "/assessment")
                            .header("Authorization", "Bearer " + adminToken))
                    .andExpect(status().isOk())
                    .andReturn());
            assertThat(reread.get("panels").get(1).get("criteria").get(0).get("sources").get(0).get("label")
                    .asText()).as("named as the author stands today").isEqualTo("Note · Renamed Colleague");
        } finally {
            db.update("UPDATE app_lm_user SET full_name = ? WHERE id = ?::uuid", author, authorId);
        }
    }

    @Test
    @DisplayName("a client representative can read the executive but neither run the AI nor read what it wrote")
    void aClientSeatSeesNoAi() throws Exception {
        String projectId = mandate("Client Seat Firm");
        String candidateId = body(mvc.perform(post(candidatesUrl(projectId))
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Seen By Client"}"""))
                .andExpect(status().isCreated())
                .andReturn()).get("id").asText();
        String clientEmail = "client@client-" + domain;
        mvc.perform(post("/api/v1/projects/" + projectId + "/representatives/invitations")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"A Client","position":"Chair","email":"%s"}
                                """.formatted(clientEmail)))
                .andExpect(status().isOk());
        String clientToken = body(mvc.perform(post("/api/v1/onboarding/accept-invitation-signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"%s","fullName":"A Client","password":"%s","termsAccepted":true}
                                """.formatted(email.latestTokenFor(clientEmail), PASSWORD)))
                .andExpect(status().isCreated())
                .andReturn()).get("accessToken").asText();

        mvc.perform(get(candidatesUrl(projectId)).header("Authorization", "Bearer " + clientToken))
                .andExpect(status().isOk());
        mvc.perform(post(candidatesUrl(projectId) + "/" + candidateId + "/background/ai")
                        .header("Authorization", "Bearer " + clientToken))
                .andExpect(status().isForbidden());
        mvc.perform(post(candidatesUrl(projectId) + "/" + candidateId + "/assessment/ai")
                        .header("Authorization", "Bearer " + clientToken))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("an AI value a researcher changes, and one they confirm, are counted against the version that proposed it")
    void aDecisionOnAnAiValueIsCountedAgainstItsVersion() throws Exception {
        String projectId = mandate("Counted Background Firm");
        enricher.answerWith(RESEARCH);
        model.answerWith(AI_ENRICHMENT);
        String candidateId = capture(projectId, "Sample Person", "sample-profile");
        int enrich = versionOf("candidate-ai-enrich");
        db.update("""
                UPDATE app_lm_person SET ai_inferred_by = jsonb_build_object(
                    'seniority', jsonb_build_object('promptId', 'candidate-ai-enrich', 'version', ?),
                    'yearsExperience', jsonb_build_object('promptId', 'candidate-ai-enrich', 'version', ?))
                WHERE id = (SELECT person_id FROM app_lm_project_candidate WHERE id = ?::uuid)
                """, enrich, enrich, candidateId);
        long changedBefore = decided("changed", "candidate-ai-enrich", enrich);
        long acceptedBefore = decided("accepted", "candidate-ai-enrich", enrich);

        saveProfile(projectId, candidateId, "\"note\":\"Called on Monday\"");
        assertThat(decided("changed", "candidate-ai-enrich", enrich)).as("an unrelated save decides nothing")
                .isEqualTo(changedBefore);

        JsonNode row = firstCandidateOf(projectId);
        mvc.perform(put(candidatesUrl(projectId) + "/" + candidateId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"%s","linkedinUrl":"%s","source":"extension","seniority":"N-2",
                                 "yearsExperience":%d,"confirmBackground":true}
                                """.formatted(row.get("fullName").asText(), row.get("linkedinUrl").asText(),
                                row.get("yearsExperience").asInt())))
                .andExpect(status().isOk());

        assertThat(decided("changed", "candidate-ai-enrich", enrich)).isEqualTo(changedBefore + 1);
        assertThat(decided("accepted", "candidate-ai-enrich", enrich)).isEqualTo(acceptedBefore + 1);
        assertThat(db.queryForObject("""
                SELECT ai_inferred_by IS NULL FROM app_lm_person
                WHERE id = (SELECT person_id FROM app_lm_project_candidate WHERE id = ?::uuid)
                """, Boolean.class, candidateId)).isTrue();
    }

    private int versionOf(String promptId) {
        return db.queryForObject("""
                SELECT version FROM app_lm_platform_prompt_label WHERE prompt_id = ? AND label = 'production'
                """, Integer.class, promptId);
    }

    private long decided(String column, String promptId, int version) {
        return db.queryForObject("SELECT coalesce(sum(" + column + "), 0) FROM app_lm_platform_prompt_outcome_daily "
                + "WHERE prompt_id = ? AND version = ?", Long.class, promptId, version);
    }

    @Test
    @DisplayName("saving the Background section confirms its AI values; any other save leaves them flagged")
    void savingBackgroundConfirmsTheAiValues() throws Exception {
        String projectId = mandate("Confirm Background Firm");
        enricher.answerWith(RESEARCH);
        model.answerWith(AI_ENRICHMENT);
        String candidateId = capture(projectId, "Sample Person", "sample-profile");

        saveProfile(projectId, candidateId, "\"note\":\"Called on Monday\"");
        assertThat(firstCandidateOf(projectId).get("aiInferredFields")).hasSize(2);

        saveProfile(projectId, candidateId, "\"confirmBackground\":true");
        JsonNode confirmed = firstCandidateOf(projectId);
        assertThat(confirmed.get("aiInferredFields")).isEmpty();
        assertThat(confirmed.get("seniority").asText()).isEqualTo("N-1");
    }

    @Test
    @DisplayName("an unusable answer is refused, writing and charging nothing, and a brief without competencies too")
    void anUnusableAnswerChargesNothing() throws Exception {
        String projectId = mandate("Failed Run Firm");
        competencies(projectId, NO_COMPETENCIES);
        String candidateId = handAdded(projectId);

        // StubChatModel's default reply binds to nothing.
        String unusable = codeOf(mvc.perform(post(candidatesUrl(projectId) + "/" + candidateId + "/background/ai")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadGateway())
                .andReturn());
        assertThat(unusable).isEqualTo("AI_UNAVAILABLE");
        assertThat(firstCandidateOf(projectId).get("aiInferredFields")).isEmpty();

        String noCriteria = codeOf(mvc.perform(post(candidatesUrl(projectId) + "/" + candidateId + "/assessment/ai")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isConflict())
                .andReturn());
        assertThat(noCriteria).isEqualTo("CANDIDATE_ASSESSMENT_NO_CRITERIA");
        assertThat(usedUnits(projectId)).isEmpty();
    }

    @Test
    @DisplayName("an empty draft is never written or charged, and with nothing left open the model is never asked")
    void anEmptyOrPointlessDraftCostsNothing() throws Exception {
        String projectId = mandate("Nothing Open Firm");
        competencies(projectId, COMPETENCIES);
        model.answerWhenSystemContains(DRAFTING_PROMPT, "{\"scores\":[],\"report\":{}}");
        String candidateId = handAdded(projectId);

        mvc.perform(post(candidatesUrl(projectId) + "/" + candidateId + "/assessment/ai")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadGateway());
        assertThat(scorecardOf(projectId, candidateId).get("aiDraftedAt").isNull()).isTrue();

        mvc.perform(put(candidatesUrl(projectId) + "/" + candidateId + "/assessment")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"version":null,"markReviewed":false,
                                 "scores":[{"panel":"technical","name":"Treasury","score":7},
                                           {"panel":"technical","name":"Reporting","score":5},
                                           {"panel":"behavioural","name":"Leadership","score":6}],
                                 "report":{"careerSummary":"a","coreValue":"b","concerns":"c","workingStyle":"d",
                                           "motivation":"e"}}"""))
                .andExpect(status().isOk());
        model.reset();

        String refused = codeOf(mvc.perform(post(candidatesUrl(projectId) + "/" + candidateId + "/assessment/ai")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isConflict())
                .andReturn());
        assertThat(refused).isEqualTo("CANDIDATE_ASSESSMENT_NOTHING_OPEN");
        assertThat(model.prompts()).isEmpty();
        assertThat(usedUnits(projectId)).isEmpty();
    }

    /** The drawer's section save: the row as it stands, with the section's fields over it. */
    private void saveProfile(String projectId, String candidateId, String patch) throws Exception {
        JsonNode row = firstCandidateOf(projectId);
        mvc.perform(put(candidatesUrl(projectId) + "/" + candidateId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"%s","linkedinUrl":"%s","source":"extension","seniority":"%s",
                                 "yearsExperience":%d,%s}
                                """.formatted(row.get("fullName").asText(), row.get("linkedinUrl").asText(),
                                row.get("seniority").asText(), row.get("yearsExperience").asInt(), patch)))
                .andExpect(status().isOk());
    }

    private JsonNode scorecardOf(String projectId, String candidateId) throws Exception {
        return body(mvc.perform(get(candidatesUrl(projectId) + "/" + candidateId + "/assessment")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn());
    }

    private String handAdded(String projectId) throws Exception {
        return body(mvc.perform(post(candidatesUrl(projectId))
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Hand Typed","title":"Group CFO",
                                 "note":"Met in Riyadh, open to a move. Reach her on hand.typed@example.com or +971 50 555 0101.",
                                 "emails":[{"value":"hand.typed@example.com"}],
                                 "phones":[{"value":"+971 50 555 0101"}],
                                 "compensation":{"currency":"AED","baseSalary":987654}}"""))
                .andExpect(status().isCreated())
                .andReturn()).get("id").asText();
    }

    private void competencies(String projectId, String body) throws Exception {
        mvc.perform(put("/api/v1/projects/" + projectId + "/position/competencies")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk());
    }

    private List<Integer> usedUnits(String projectId) {
        return db.queryForList("SELECT units FROM app_lm_usage_event WHERE project_id = ?::uuid AND kind = ?",
                Integer.class, projectId, "AI_ENRICH");
    }

    private String capture(String projectId, String fullName, String slug) throws Exception {
        return body(mvc.perform(post(candidatesUrl(projectId))
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"%s","source":"extension",
                                 "linkedinUrl":"https://www.linkedin.com/in/%s"}
                                """.formatted(fullName, slug)))
                .andExpect(status().isCreated())
                .andReturn()).get("id").asText();
    }

    private void undoCapture(String projectId, String candidateId) throws Exception {
        mvc.perform(delete(candidatesUrl(projectId) + "/" + candidateId + "?withFiledCompany=true")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());
    }

    private JsonNode companiesInUniverse(String projectId) throws Exception {
        return body(mvc.perform(get(triageUrl(projectId) + "?status=inUniverse")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn()).get("companies");
    }

    private void captureWith(String projectId, String background) throws Exception {
        mvc.perform(post(candidatesUrl(projectId))
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Sample Person","source":"extension",
                                 "linkedinUrl":"https://www.linkedin.com/in/sample-profile",%s}
                                """.formatted(background)))
                .andExpect(status().isCreated());
    }

    private JsonNode poolRow() throws Exception {
        return body(mvc.perform(get("/api/v1/candidates")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn()).get("people").get(0);
    }

    private JsonNode firstCandidateOf(String projectId) throws Exception {
        return body(mvc.perform(get(candidatesUrl(projectId))
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn()).get("candidates").get(0);
    }

    private static String candidatesUrl(String projectId) {
        return "/api/v1/projects/" + projectId + "/candidates";
    }

    private static String triageUrl(String projectId) {
        return "/api/v1/projects/" + projectId + "/triage";
    }

    private String mandate(String firmName) throws Exception {
        String alok = "alok@" + domain;
        switchOnPeopleAi(createWorkspace(verifiedUser("Alok Kumar", alok), firmName));
        adminToken = login(alok);
        return mandateInSameWorkspace("Head of Retail");
    }

    private String mandateWithAiOff(String firmName) throws Exception {
        String alok = "alok@" + domain;
        switchOffPeopleAi(createWorkspace(verifiedUser("Alok Kumar", alok), firmName));
        adminToken = login(alok);
        return mandateInSameWorkspace("Head of Retail");
    }

    private String mandateInSameWorkspace(String positionTitle) throws Exception {
        String clientId = body(mvc.perform(post("/api/v1/clients")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"customName":"%s Unit"}""".formatted(positionTitle)))
                .andReturn()).get("id").asText();
        return body(mvc.perform(post("/api/v1/projects")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"clientId":"%s","positionTitle":"%s"}
                                """.formatted(clientId, positionTitle)))
                .andReturn()).get("id").asText();
    }

    /** Background is the team's record alone: no research or model answer writes any of it (#1468). */
    private void assertNoBackground(JsonNode candidate) {
        assertThat(candidate.has("nationality")).as("background never rides the candidate read").isFalse();
        assertThat(db.queryForMap("select gender, nationality, local_national from app_lm_person where id = ?::uuid",
                candidate.get("personId").asText()))
                .containsEntry("gender", null).containsEntry("nationality", null).containsEntry("local_national", null);
    }
}
