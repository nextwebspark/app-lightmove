package app.lightmove.api.enrichment.candidate.service;

import app.lightmove.api.candidate.constant.ScorecardReportSection;
import app.lightmove.api.candidate.model.AiScorecardDraft;
import app.lightmove.api.candidate.model.CandidateDossier;
import app.lightmove.api.candidate.model.CandidateScorecard;
import app.lightmove.api.candidate.model.CriterionScore;
import app.lightmove.api.candidate.model.ScorecardReport;
import app.lightmove.api.common.constant.CompetencyPanel;
import app.lightmove.api.core.llm.model.AttributedAnswer;
import app.lightmove.api.core.llm.model.BlockedAnswer;
import app.lightmove.api.core.llm.service.StructuredPrompt;
import app.lightmove.api.core.llm.service.StructuredPromptFactory;
import app.lightmove.api.position.model.AssessmentBrief;
import app.lightmove.api.position.model.BriefCompetency;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * One model call drafting a consultant's assessment from the profile, the team's notes, the documents on file and the
 * transcripts of the calls the position recorded: a score out of 10, its evidence and the material it rests on per
 * competency, and the five report sections. Behaviour is drafted from notes and calls alone
 * ({@link BehaviouralEvidenceRule}); with neither on file the behavioural competencies are not asked about at all. The
 * total out of 100 is never the model's — {@code ScorecardScoring} weighs the scores exactly as it weighs a
 * consultant's.
 */
@Service
@Slf4j
public class CandidateScorecardDrafter {

    private static final String PROMPT_ID = "candidate-scorecard-draft";

    private static final String BLOCKED =
            "{\"scores\":[],\"report\":{\"careerSummary\":\"" + BlockedAnswer.MARKER + "\"}}";

    static final String BEHAVIOURAL_NOT_ASKED = "Behavioural competencies are not scored here: there is no note or "
            + "call transcript on file. Answer workingStyle and motivation null with insufficientEvidence true.";

    /** What is sent beside the instructions: the same text for every call, filled from the dossier and the brief. */
    static final String USER_MESSAGE = """
            THE CANDIDATE (their LinkedIn profile; its id is P)
            {profile}

            NOTES ON FILE (the team's own, newest first, each led by its id)
            {notes}

            CALL TRANSCRIPTS (newest first, each led by its id; time into the call, speaker, words)
            {transcripts}

            DOCUMENTS ON FILE (each led by its id)
            {documents}

            THE ROLE
            Title: {roleTitle}
            Level: {seniority}
            Department: {department}
            Location: {location}
            About the role: {narrative}
            Business driver: {businessDriver}
            Strategic priorities: {priorities}

            Responsibilities:
            {responsibilities}

            Selection criteria:
            {criteria}

            Competencies to score (technical carries {technicalShare}% of the assessment, behavioural the rest):
            {competencies}
            """;

    private final StructuredPrompt prompt;

    public CandidateScorecardDrafter(StructuredPromptFactory prompts) {
        this.prompt = prompts.create(PROMPT_ID, BLOCKED);
    }

    /**
     * Empty when there is nothing to score, the model could not be reached, or it answered nothing usable — a draft
     * with no score and no section is never written or charged. A blocked prompt is asked again without the call
     * transcripts, then refused.
     */
    Optional<AiScorecardDraft> draft(CandidateDossier dossier, AssessmentBrief brief, MaterialText material) {
        Map<String, BriefCompetency> competencyById = idsOf(brief.competencies().competencies());
        if (competencyById.isEmpty()) {
            return Optional.empty();
        }
        BehaviouralEvidenceRule rule = new BehaviouralEvidenceRule(material);
        AttributedAnswer<ModelAnswer> attributed;
        try {
            attributed = ask(dossier, brief, material, askedOf(competencyById, material));
        } catch (RuntimeException e) {
            log.warn("Candidate scorecard draft skipped: {}", e.toString());
            return Optional.empty();
        }
        ModelAnswer answered = attributed.answer();
        if (answered == null) {
            return Optional.empty();
        }
        if (answered.report() != null && BlockedAnswer.matches(answered.report().careerSummary())) {
            if (material.transcriptCount() > 0) {
                // Anyone in a call speaks into its transcript and nobody can reword it, so a remark there costs the
                // calls' evidence, never the whole assessment.
                log.info("Candidate scorecard draft asked again without the call transcripts the guard stopped");
                return draft(dossier, brief, material.withoutTranscripts());
            }
            throw AiRefusals.blockedText();
        }
        AiScorecardDraft draft = new AiScorecardDraft(scoresOf(answered.scores(), competencyById, rule),
                reportOf(answered.report(), answered.reportSources(), rule), attributed.answeredBy());
        return draftsAnything(draft) ? Optional.of(draft) : Optional.empty();
    }

    /** Insufficient-evidence marks only ride along with a draft: on their own the model answered nothing usable. */
    private static boolean draftsAnything(AiScorecardDraft draft) {
        boolean scored = draft.scores().stream().anyMatch(score -> !score.insufficientEvidence());
        boolean written = Arrays.stream(ScorecardReportSection.values())
                .anyMatch(section -> draft.report().textOf(section) != null);
        return scored || written;
    }

    /** The competencies put to the model: the behavioural ones only when a note or a call could speak to them. */
    static Map<String, BriefCompetency> askedOf(Map<String, BriefCompetency> competencyById, MaterialText material) {
        if (material.speaksToBehaviour()) {
            return competencyById;
        }
        Map<String, BriefCompetency> asked = new LinkedHashMap<>();
        competencyById.forEach((id, competency) -> {
            if (competency.panel() != CompetencyPanel.BEHAVIOURAL) {
                asked.put(id, competency);
            }
        });
        return asked;
    }

    private AttributedAnswer<ModelAnswer> ask(CandidateDossier dossier, AssessmentBrief brief, MaterialText material,
                                              Map<String, BriefCompetency> asked) {
        return prompt.askAttributed(ModelAnswer.class, user -> user.text(USER_MESSAGE)
                .param("profile", DossierText.of(dossier))
                .param("notes", material.notes())
                .param("transcripts", material.transcripts())
                .param("documents", material.documents())
                .param("roleTitle", DossierText.orNotStated(brief.roleTitle()))
                .param("seniority", brief.seniority() == null ? DossierText.NOT_STATED : brief.seniority().value())
                .param("department", DossierText.orNotStated(brief.department()))
                .param("location", DossierText.placeOf(brief.locationCity(), brief.locationCountry()))
                .param("narrative", DossierText.orNotStated(brief.narrative()))
                .param("businessDriver", DossierText.orNotStated(brief.businessDriver()))
                .param("priorities", DossierText.listOf(brief.strategicPriorities()))
                .param("responsibilities", linesOf(brief.responsibilities()))
                .param("criteria", brief.criteria().isEmpty() ? DossierText.NOT_STATED : brief.criteria().stream()
                        .map(criterion -> "- (%s) %s".formatted(
                                criterion.mode().name().toLowerCase(Locale.ROOT), criterion.text()))
                        .collect(Collectors.joining("\n")))
                .param("technicalShare", brief.competencies().technicalShare())
                .param("competencies", competenciesText(asked, material)));
    }

    private static String competenciesText(Map<String, BriefCompetency> asked, MaterialText material) {
        List<String> lines = new ArrayList<>();
        asked.forEach((id, competency) -> lines.add("- %s [%s, weight %d] %s%s".formatted(id,
                competency.panel().value(), competency.weight(), competency.name(),
                competency.description() == null ? "" : ": " + competency.description())));
        if (!material.speaksToBehaviour()) {
            lines.add(BEHAVIOURAL_NOT_ASKED);
        }
        return String.join("\n", lines);
    }

    /** T1, T2, … for the technical panel and B1, B2, … for the behavioural, each in the brief's own order. */
    static Map<String, BriefCompetency> idsOf(List<BriefCompetency> competencies) {
        Map<String, BriefCompetency> byId = new LinkedHashMap<>();
        int technical = 0;
        int behavioural = 0;
        for (BriefCompetency competency : competencies) {
            String id = competency.panel() == CompetencyPanel.TECHNICAL ? "T" + ++technical : "B" + ++behavioural;
            byId.put(id, competency);
        }
        return byId;
    }

    private static List<CriterionScore> scoresOf(List<ModelScore> answered,
                                                 Map<String, BriefCompetency> competencyById,
                                                 BehaviouralEvidenceRule rule) {
        Map<String, CriterionScore> byKey = new LinkedHashMap<>();
        for (ModelScore score : answered == null ? List.<ModelScore>of() : answered) {
            BriefCompetency competency = score.id() == null ? null
                    : competencyById.get(score.id().trim().toUpperCase(Locale.ROOT));
            if (competency == null) {
                continue;
            }
            rule.scoreOf(competency, scoreOf(score.score()), trimmed(score.evidence(), CandidateScorecard.MAX_EVIDENCE),
                            score.sources(), Boolean.TRUE.equals(score.insufficientEvidence()))
                    .ifPresent(drafted -> byKey.putIfAbsent(drafted.matchKey(), drafted));
        }
        if (!rule.materialSpeaksToBehaviour()) {
            competencyById.values().stream()
                    .filter(competency -> competency.panel() == CompetencyPanel.BEHAVIOURAL)
                    .map(BehaviouralEvidenceRule::lackingEvidenceFor)
                    .forEach(lacking -> byKey.put(lacking.matchKey(), lacking));
        }
        return new ArrayList<>(byKey.values());
    }

    private static Integer scoreOf(Integer score) {
        return score == null || score < CandidateScorecard.MIN_SCORE || score > CandidateScorecard.MAX_SCORE
                ? null : score;
    }

    private static ScorecardReport reportOf(ModelReport answered, ModelReportSources sources,
                                            BehaviouralEvidenceRule rule) {
        ModelReport text = answered == null ? new ModelReport(null, null, null, null, null) : answered;
        ScorecardReport report = ScorecardReport.empty();
        int max = CandidateScorecard.MAX_REPORT_SECTION;
        for (ScorecardReportSection section : ScorecardReportSection.values()) {
            BehaviouralEvidenceRule.ReportSectionDraft ruled = rule.sectionOf(section,
                    trimmed(text.textOf(section), max), sources == null ? List.of() : sources.idsOf(section));
            report = report.withText(section, ruled.text()).withEvidence(ruled.evidence());
        }
        return report;
    }

    private static String trimmed(String text, int max) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String stripped = text.strip();
        return stripped.length() <= max ? stripped : stripped.substring(0, max).strip();
    }

    private static String linesOf(List<String> lines) {
        return lines.isEmpty() ? DossierText.NOT_STATED
                : lines.stream().map(line -> "- " + line).collect(Collectors.joining("\n"));
    }

    private record ModelAnswer(List<ModelScore> scores, ModelReport report, ModelReportSources reportSources) {}

    private record ModelScore(String id, String evidence, Integer score, List<String> sources,
                              Boolean insufficientEvidence) {}

    private record ModelReport(String careerSummary, String coreValue, String concerns, String workingStyle,
                               String motivation) {

        String textOf(ScorecardReportSection section) {
            return switch (section) {
                case CAREER_SUMMARY -> careerSummary;
                case CORE_VALUE -> coreValue;
                case CONCERNS -> concerns;
                case WORKING_STYLE -> workingStyle;
                case MOTIVATION -> motivation;
            };
        }
    }

    private record ModelSectionSources(List<String> sources, Boolean insufficientEvidence) {}

    private record ModelReportSources(ModelSectionSources careerSummary, ModelSectionSources coreValue,
                                      ModelSectionSources concerns, ModelSectionSources workingStyle,
                                      ModelSectionSources motivation) {

        List<String> idsOf(ScorecardReportSection section) {
            ModelSectionSources cited = switch (section) {
                case CAREER_SUMMARY -> careerSummary;
                case CORE_VALUE -> coreValue;
                case CONCERNS -> concerns;
                case WORKING_STYLE -> workingStyle;
                case MOTIVATION -> motivation;
            };
            return cited == null || Boolean.TRUE.equals(cited.insufficientEvidence()) || cited.sources() == null
                    ? List.of() : cited.sources();
        }
    }
}
