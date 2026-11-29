package app.lightmove.api.candidate.model;

import static org.assertj.core.api.Assertions.assertThat;

import app.lightmove.api.candidate.constant.BackgroundField;
import app.lightmove.api.candidate.constant.CandidateSource;
import app.lightmove.api.candidate.constant.ContactSource;
import app.lightmove.api.candidate.constant.EnrichmentVendor;
import app.lightmove.api.candidate.constant.Gender;
import app.lightmove.api.common.constant.Seniority;
import app.lightmove.api.core.llm.model.PromptVersionRef;
import app.lightmove.api.triagecompany.constant.TriageCompanyStatus;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * The two rules enrichment lives by, on the person it researches: vendor data never outranks a researcher, and a drawer edit never
 * wipes the fields the drawer has never heard of.
 */
class CandidateEnrichmentTest {

    private static final EnrichedProfile RESEARCH = new EnrichedProfile(
            "Group CFO", "Finance leader across GCC retail.", "Al Rawabi Dairy",
            "https://www.linkedin.com/company/alrawabi/", "https://media.example.com/alrawabi.png",
            "Dubai", "United Arab Emirates",
            List.of(new CandidateCareerEntry("Al Rawabi Dairy", "Group CFO", "2021 – Present", null)),
            List.of(new CandidateEducationEntry("AUC", "MBA, Finance", "2010 - 2012")),
            List.of("Financial Planning"), List.of("English", "Arabic"), null,
            EnrichmentVendor.BRIGHTDATA);

    private static final InferredBackground PROPOSED = new InferredBackground(14, Seniority.N_MINUS_1);

    @Test
    @DisplayName("research fills in what nobody typed")
    void researchFillsWhatNobodyTyped() {
        Person person = captured(details("Sample Person", null, null, null, null, null));

        person.enrich(RESEARCH);

        assertThat(person.getTitle()).isEqualTo("Group CFO");
        assertThat(person.getSummary()).isEqualTo("Finance leader across GCC retail.");
        assertThat(person.getLocationCity()).isEqualTo("Dubai");
        assertThat(person.getLocationCountry()).isEqualTo("United Arab Emirates");
        assertThat(person.getProfile().career()).hasSize(1);
        assertThat(person.getProfile().languages()).containsExactly("English", "Arabic");
        assertThat(person.getProfile().education()).hasSize(1);
        assertThat(person.getProfile().skills()).containsExactly("Financial Planning");
        assertThat(person.getProfile().enrichedAt()).isNotNull();
        assertThat(person.getEnrichedBy()).isEqualTo(EnrichmentVendor.BRIGHTDATA);
    }

    @Test
    @DisplayName("research holds no more posts or languages than a profile save carries, the most recent kept")
    void researchFitsWhatAProfileSaveCarries() {
        List<CandidateCareerEntry> posts = IntStream.rangeClosed(1, 30)
                .mapToObj(index -> new CandidateCareerEntry("Company " + index, "Director", null, null))
                .toList();
        List<String> languages = new ArrayList<>(IntStream.rangeClosed(1, 24)
                .mapToObj(index -> "Language " + index).toList());
        languages.add("x".repeat(CandidateProfile.LONGEST_LANGUAGE + 1));

        EnrichedProfile research = new EnrichedProfile(null, null, null, null, null, null, null, posts, List.of(),
                List.of(), languages, null, EnrichmentVendor.HARVESTAPI);

        assertThat(research.career()).hasSize(CandidateProfile.MOST_CAREER_POSTS);
        assertThat(research.career().getFirst().company()).isEqualTo("Company 1");
        assertThat(research.languages()).hasSize(CandidateProfile.MOST_LANGUAGES)
                .allMatch(language -> language.length() <= CandidateProfile.LONGEST_LANGUAGE);
    }

    @Test
    @DisplayName("a corrected address keeps the old research until the new one lands, then that replaces it")
    void aCorrectedProfileKeepsItsResearchUntilTheNewOneLands() {
        Person person = captured(details("Sample Person", null, null, null, null, null));
        person.enrich(RESEARCH);

        person.describe(atProfile("https://www.linkedin.com/in/another-person"), ContactSource.MANUAL);
        assertThat(person.isResearched()).isTrue();
        assertThat(person.getProfile().education()).extracting(CandidateEducationEntry::school).containsExactly("AUC");

        person.replaceResearch(new EnrichedProfile(null, null, null, null, null, null, null, List.of(),
                List.of(new CandidateEducationEntry("LBS", "MSc", "2015")), List.of("Treasury"), List.of(), null,
                EnrichmentVendor.HARVESTAPI));
        assertThat(person.getProfile().education()).extracting(CandidateEducationEntry::school).containsExactly("LBS");
        assertThat(person.getProfile().skills()).containsExactly("Treasury");
        assertThat(person.getEnrichedBy()).isEqualTo(EnrichmentVendor.HARVESTAPI);
        // What the drawer itself edits is the researcher's, and stays.
        assertThat(person.getProfile().languages()).containsExactly("English", "Arabic");
    }

    @Test
    @DisplayName("refreshed research replaces what only research writes and fills only what nobody typed")
    void refreshedResearchNeverOverwritesAnEdit() {
        Person person = captured(details("Sample Person", "Chief Financial Officer", null, null, null, null));
        person.enrich(RESEARCH);

        person.refreshResearch(new EnrichedProfile("Group CEO", "A new about.", null, null, null, "Riyadh",
                "Saudi Arabia", List.of(new CandidateCareerEntry("New Co", "Group CEO", "2026 – Present", null)),
                List.of(new CandidateEducationEntry("LBS", "MSc", "2015")), List.of("Treasury"), List.of("French"),
                null, EnrichmentVendor.HARVESTAPI));

        assertThat(person.getTitle()).isEqualTo("Chief Financial Officer");
        assertThat(person.getSummary()).isEqualTo("Finance leader across GCC retail.");
        assertThat(person.getLocationCity()).isEqualTo("Dubai");
        assertThat(person.getProfile().career()).extracting(CandidateCareerEntry::company)
                .containsExactly("Al Rawabi Dairy");
        assertThat(person.getProfile().languages()).containsExactly("English", "Arabic");
        assertThat(person.getProfile().education()).extracting(CandidateEducationEntry::school).containsExactly("LBS");
        assertThat(person.getProfile().skills()).containsExactly("Treasury");
        assertThat(person.getEnrichedBy()).isEqualTo(EnrichmentVendor.HARVESTAPI);
    }

    @Test
    @DisplayName("a refresh that finds no education or skills keeps the ones on file")
    void aThinRefreshKeepsWhatIsOnFile() {
        Person person = captured(details("Sample Person", null, null, null, null, null));
        person.enrich(RESEARCH);

        person.refreshResearch(new EnrichedProfile(null, null, null, null, null, null, null, List.of(), List.of(),
                List.of(), List.of(), null, EnrichmentVendor.BRIGHTDATA));

        assertThat(person.getProfile().education()).extracting(CandidateEducationEntry::school).containsExactly("AUC");
        assertThat(person.getProfile().skills()).containsExactly("Financial Planning");
    }

    @Test
    @DisplayName("a refresh fills a title cleared to blank")
    void aRefreshFillsABlankTitle() {
        Person person = captured(details("Sample Person", " ", null, null, null, null));

        person.refreshResearch(new EnrichedProfile("Group CEO", null, null, null, null, null, null, List.of(),
                List.of(), List.of(), List.of(), null, EnrichmentVendor.BRIGHTDATA));

        assertThat(person.getTitle()).isEqualTo("Group CEO");
    }

    @Test
    @DisplayName("an unresearched candidate names no provider")
    void anUnresearchedCandidateNamesNoProvider() {
        Person person = captured(details("Sample Person", null, null, null, null, null));

        assertThat(person.getEnrichedBy()).isNull();
    }

    @Test
    @DisplayName("research never overwrites what a researcher already wrote")
    void researchNeverOverwritesTheResearcher() {
        CandidateDetails typed = new CandidateDetails("Sample Person", "CFO, as we met them",
                null, "The Firm They Told Us", null,
                null, null, "UAE", "Abu Dhabi", null, null, null, "Our own read of them.", null,
                CandidateCompensation.unknown(), MoveExpectations.unknown(),
                new CandidateProfile(
                        List.of(new CandidateCareerEntry("The Firm They Told Us", "CFO", "2019 –", null)),
                        List.of("French"), null, null, null, null),
                null);
        Person person = captured(typed);

        person.enrich(RESEARCH);

        assertThat(person.getTitle()).isEqualTo("CFO, as we met them");
        assertThat(person.getSummary()).isEqualTo("Our own read of them.");
        assertThat(person.getLocationCity()).isEqualTo("Abu Dhabi");
        assertThat(person.getProfile().career().getFirst().company())
                .isEqualTo("The Firm They Told Us");
        assertThat(person.getProfile().languages()).containsExactly("French");
        // The fields only research writes still land.
        assertThat(person.getProfile().education()).hasSize(1);
        assertThat(person.getProfile().skills()).containsExactly("Financial Planning");
    }

    @Test
    @DisplayName("a proposed background fills the empty fields and flags each one")
    void aProposedBackgroundIsFilledAndFlagged() {
        Person person = captured(details("Sample Person", null, null, null, null, null));

        assertThat(person.proposeBackground(PROPOSED, null)).isTrue();

        assertThat(person.getYearsExperience()).isEqualTo(14);
        assertThat(person.getSeniorityLevel()).isEqualTo(Seniority.N_MINUS_1);
        assertThat(person.getGender()).isNull();
        assertThat(person.getNationality()).isNull();
        assertThat(person.getAiInferredFields()).containsExactlyInAnyOrder("yearsExperience", "seniority");
    }

    @Test
    @DisplayName("a proposal never overwrites a background already on the row, and flags nothing")
    void aProposalNeverOverwritesAnExistingBackground() {
        Person person = captured(detailsWithBackground("Omani", Gender.MALE, 20, Seniority.C_SUITE));

        assertThat(person.proposeBackground(PROPOSED, null)).isFalse();

        assertThat(person.getNationality()).isEqualTo("Omani");
        assertThat(person.getGender()).isEqualTo(Gender.MALE);
        assertThat(person.getYearsExperience()).isEqualTo(20);
        assertThat(person.getSeniorityLevel()).isEqualTo(Seniority.C_SUITE);
        assertThat(person.getAiInferredFields()).isEmpty();
    }

    @Test
    @DisplayName("a researcher changing an inferred value clears its flag")
    void editingAnInferredValueClearsItsFlag() {
        Person person = captured(details("Sample Person", null, null, null, null, null));
        person.proposeBackground(PROPOSED, null);

        person.describe(detailsWithBackground("Western expat", Gender.FEMALE, 14, Seniority.N_MINUS_2),
                ContactSource.MANUAL);

        // Seniority changed; yearsExperience was resubmitted unchanged, so nothing about it was actually
        // reviewed and its flag stands. The typed nationality and gender were never the model's.
        assertThat(person.getAiInferredFields()).containsExactly("yearsExperience");
    }

    @Test
    @DisplayName("resubmitting an inferred value unchanged leaves it flagged")
    void resubmittingTheSameInferredValueLeavesItFlagged() {
        Person person = captured(details("Sample Person", null, null, null, null, null));
        person.proposeBackground(PROPOSED, null);

        person.describe(detailsWithBackground("Emirati", Gender.FEMALE, 14, Seniority.N_MINUS_1),
                ContactSource.MANUAL);

        assertThat(person.getAiInferredFields()).containsExactlyInAnyOrder("yearsExperience", "seniority");
    }

    @Test
    @DisplayName("a gender or nationality the AI flagged before #1468 becomes the researcher's once they change it")
    void changingARetiredGuessClearsItsFlag() {
        Person person = captured(detailsWithBackground("Emirati", Gender.MALE, null, null));
        ReflectionTestUtils.setField(person, "aiInferredFields",
                new HashSet<>(Set.of(RetiredInference.GENDER, RetiredInference.NATIONALITY)));

        person.describe(detailsWithBackground("Emirati", Gender.FEMALE, null, null), ContactSource.MANUAL);

        assertThat(person.getAiInferredFields()).as("the unchanged nationality stays a guess")
                .containsExactly(RetiredInference.NATIONALITY);
    }

    @Test
    @DisplayName("saving the Background section confirms every AI-proposed value in it")
    void confirmingTheBackgroundClearsEveryFlag() {
        Person person = captured(details("Sample Person", null, null, null, null, null));
        person.proposeBackground(PROPOSED, null);

        person.confirmBackground();

        assertThat(person.getAiInferredFields()).isEmpty();
        assertThat(person.getSeniorityLevel()).isEqualTo(Seniority.N_MINUS_1);
    }

    @Test
    @DisplayName("each value the model filled remembers the prompt version that proposed it, until a person decides")
    void aFilledValueRemembersItsPromptVersion() {
        PromptVersionRef enrich = new PromptVersionRef("candidate-ai-enrich", 4);
        Person person = captured(detailsWithBackground(null, null, 20, null));

        person.proposeBackground(PROPOSED, enrich);

        assertThat(person.inferredBy()).containsOnly(Map.entry("seniority", enrich));

        person.describe(detailsWithBackground(null, null, 20, Seniority.N_MINUS_2), ContactSource.MANUAL);
        assertThat(person.inferredBy()).as("the changed seniority is no longer the model's").isEmpty();
    }

    @Test
    @DisplayName("only the empty fields a model may propose are named as missing, never nationality or gender")
    void missingBackgroundNamesOnlyTheEmptyFields() {
        Person person = captured(detailsWithBackground(null, null, 20, null));

        assertThat(person.missingBackground()).containsExactly(BackgroundField.SENIORITY);
    }

    @Test
    @DisplayName("research names the employer for a mandate that recorded none")
    void researchNamesAnUnrecordedEmployer() {
        Candidate candidate = onMandate(null, details("Sample Person", null, null, null, null, null));

        candidate.adoptEmployer(RESEARCH.employerName());

        assertThat(candidate.getCompanyName()).isEqualTo("Al Rawabi Dairy");
    }

    @Test
    @DisplayName("research never replaces the employer a researcher typed")
    void researchKeepsATypedEmployer() {
        Candidate candidate = onMandate(null, details("Sample Person", null, "The Firm They Told Us", null, null, null));

        candidate.adoptEmployer(RESEARCH.employerName());

        assertThat(candidate.getCompanyName()).isEqualTo("The Firm They Told Us");
    }

    @Test
    @DisplayName("a mapped candidate's employer is the triage snapshot, never the vendor's answer")
    void aMappedCandidateKeepsTheSnapshotEmployer() {
        Candidate candidate = onMandate(UUID.randomUUID(),
                details("Sample Person", null, "Snapshot Co", null, null, null));

        candidate.adoptEmployer(RESEARCH.employerName());

        assertThat(candidate.getCompanyName()).isEqualTo("Snapshot Co");
    }

    @Test
    @DisplayName("a drawer edit replaces what it renders and carries the rest of the profile along")
    void aDrawerEditKeepsEnrichment() {
        Person person = captured(details("Sample Person", null, null, null, null, null));
        person.enrich(RESEARCH);
        String enrichedAt = person.getProfile().enrichedAt();

        person.describe(details("Sample Person", "CFO", null, null,
                List.of(new CandidateCareerEntry("Corrected Employer", "CFO", "2020 –", null)),
                List.of("English")), ContactSource.MANUAL);

        assertThat(person.getProfile().career().getFirst().company()).isEqualTo("Corrected Employer");
        assertThat(person.getProfile().languages()).containsExactly("English");
        // The regression this guards: the drawer resubmits only what it renders, and a wholesale
        // profile replace wiped these on the first edit after enrichment.
        assertThat(person.getProfile().education()).hasSize(1);
        assertThat(person.getProfile().skills()).containsExactly("Financial Planning");
        assertThat(person.getProfile().enrichedAt()).isEqualTo(enrichedAt);
        assertThat(person.getProfile().employer()).isEqualTo(new ResearchedEmployerMark("Al Rawabi Dairy",
                "https://media.example.com/alrawabi.png"));
    }

    @Test
    @DisplayName("research resolving the employer maps the person and snapshots the name")
    void employByMapsAndSnapshots() {
        Candidate candidate = onMandate(null, details("Sample Person", null, null, null, null, null));
        UUID companyId = UUID.randomUUID();

        candidate.employBy(companyId, "Al Rawabi Dairy", TriageCompanyStatus.SHORTLISTED, false);

        assertThat(candidate.getTriageCompanyId()).isEqualTo(companyId);
        assertThat(candidate.getCompanyName()).isEqualTo("Al Rawabi Dairy");
        assertThat(candidate.getTriageStatus()).isEqualTo(TriageCompanyStatus.SHORTLISTED);
    }

    private static Person captured(CandidateDetails details) {
        return Person.founded(UUID.randomUUID(), UUID.randomUUID(), CandidateSource.EXTENSION, details);
    }

    private static Candidate onMandate(UUID triageCompanyId, CandidateDetails details) {
        return Candidate.mapped(UUID.randomUUID(), UUID.randomUUID(), triageCompanyId,
                TriageCompanyStatus.IN_UNIVERSE, captured(details),
                CandidateSource.EXTENSION, PipelineTestStatuses.identified(), details);
    }

    private static CandidateDetails details(String fullName, String title, String employerName,
                                            String summary, List<CandidateCareerEntry> career,
                                            List<String> languages) {
        return new CandidateDetails(fullName, title, null, employerName,
                null, null, "https://www.linkedin.com/in/sample-profile", null, null, null, null,
                null, summary, null, CandidateCompensation.unknown(), MoveExpectations.unknown(),
                new CandidateProfile(career, languages, null, null, null, null), null);
    }

    private static CandidateDetails atProfile(String linkedinUrl) {
        return new CandidateDetails("Sample Person", null, null, null,
                null, null, linkedinUrl, null, null, null, null,
                null, null, null, CandidateCompensation.unknown(), MoveExpectations.unknown(),
                new CandidateProfile(List.of(), List.of("English", "Arabic"), null, null, null, null), null);
    }

    private static CandidateDetails detailsWithBackground(String nationality, Gender gender,
                                                           Integer yearsExperience, Seniority seniority) {
        return new CandidateDetails("Sample Person", null, seniority, null,
                null, null, "https://www.linkedin.com/in/sample-profile", null, null, nationality,
                gender, yearsExperience, null, null, CandidateCompensation.unknown(), MoveExpectations.unknown(),
                CandidateProfile.empty(), null);
    }
}
