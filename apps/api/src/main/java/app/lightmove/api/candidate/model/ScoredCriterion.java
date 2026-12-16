package app.lightmove.api.candidate.model;

import app.lightmove.api.common.constant.CompetencyPanel;
import java.util.List;
import org.springframework.modulith.NamedInterface;

/**
 * A criterion with what it is worth and what it scored.
 *
 * @param weightInPanel its weight as a share of its panel's, 0–100
 * @param maxPoints     what a 10 would earn, out of the assessment's 100
 * @param sources       what the AI drafted the held value from
 */
@NamedInterface(name = "api", propagate = false)
public record ScoredCriterion(
        CompetencyPanel panel,
        String name,
        String description,
        int weight,
        int weightInPanel,
        int maxPoints,
        Integer score,
        int points,
        String evidence,
        List<EvidenceSource> sources,
        boolean insufficientEvidence
) {}
