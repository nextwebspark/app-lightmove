package app.lightmove.api.candidate.model;

import app.lightmove.api.common.constant.CompetencyPanel;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.springframework.modulith.NamedInterface;

/**
 * One criterion's score as stored, with the criterion it was given against as it stood then. The brief's
 * competencies have no stable id — each save of that step replaces the list — so the score is matched back
 * on panel and name, and keeps its own weight for the day the brief drops the criterion.
 *
 * @param score                0–10, or null: scored nothing yet, which is an open question rather than a zero
 * @param sources              what the AI drafted it from; empty on a person's own, and once a person changes it
 * @param insufficientEvidence the AI was not allowed to score it — a behavioural competency no note or call speaks
 *                             to (#1469). It holds no score and no evidence, and is nobody's judgement
 */
@JsonIgnoreProperties(ignoreUnknown = true)
@NamedInterface(name = "api", propagate = false)
public record CriterionScore(CompetencyPanel panel, String name, int weight, Integer score, String evidence,
                             List<EvidenceSource> sources, boolean insufficientEvidence) {

    public CriterionScore {
        sources = sources == null ? List.of() : List.copyOf(sources);
    }

    public CriterionScore(CompetencyPanel panel, String name, int weight, Integer score, String evidence) {
        this(panel, name, weight, score, evidence, List.of(), false);
    }

    public static CriterionScore lackingEvidence(CompetencyPanel panel, String name, int weight) {
        return new CriterionScore(panel, name, weight, null, null, List.of(), true);
    }

    public String matchKey() {
        return keyOf(panel, name);
    }

    // Never isEmpty(): Hibernate's JSON mapper read it as an "empty" property, wrote it into the column and then
    // refused to read it back, so the first save with a score answered 500.
    public boolean holdsNothing() {
        return score == null && (evidence == null || evidence.isBlank());
    }

    /** Whether two scores say the same thing. The weight is the brief's, not a judgement, so it is not compared. */
    public boolean sameJudgementAs(CriterionScore other) {
        return other != null && Objects.equals(score, other.score) && Objects.equals(evidence, other.evidence);
    }

    public CriterionScore withSources(List<EvidenceSource> kept) {
        return new CriterionScore(panel, name, weight, score, evidence, kept, insufficientEvidence);
    }

    /** The same judgement under the criterion's spelling and weight as the brief has them today. */
    public CriterionScore against(ScorecardCriterion criterion) {
        return new CriterionScore(criterion.panel(), criterion.name(), criterion.weight(), score, evidence, sources,
                insufficientEvidence);
    }

    public static String keyOf(CompetencyPanel panel, String name) {
        return panel.name() + ":" + name.strip().toLowerCase(Locale.ROOT);
    }
}
