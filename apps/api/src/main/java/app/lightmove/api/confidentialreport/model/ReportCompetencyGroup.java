package app.lightmove.api.confidentialreport.model;

import java.math.BigDecimal;
import java.util.List;

/**
 * A panel of competencies (Technical, Behavioural…), its share of the overall score in percent, and the points it
 * earned out of that share, as the Assessment tab tallies them — never worked out again here, so the two agree.
 */
public record ReportCompetencyGroup(String label, int sharePercent, BigDecimal points,
                                    List<ReportCompetency> competencies) {

    public ReportCompetencyGroup {
        competencies = List.copyOf(competencies);
    }
}
