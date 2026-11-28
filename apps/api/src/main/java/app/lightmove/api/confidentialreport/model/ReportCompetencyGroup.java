package app.lightmove.api.confidentialreport.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/** A panel of competencies (Technical, Behavioural…) and its share of the overall score in percent. */
public record ReportCompetencyGroup(String label, int sharePercent, List<ReportCompetency> competencies) {

    private static final BigDecimal TEN = BigDecimal.TEN;
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    public ReportCompetencyGroup {
        competencies = List.copyOf(competencies);
    }

    /** What the group adds to the overall score out of 100: each score out of ten, times its weight, times the share. */
    public BigDecimal points() {
        return competencies.stream()
                .map(competency -> competency.score().divide(TEN, 6, RoundingMode.HALF_UP)
                        .multiply(BigDecimal.valueOf(competency.weightPercent())).divide(HUNDRED, 6, RoundingMode.HALF_UP)
                        .multiply(BigDecimal.valueOf(sharePercent)))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
