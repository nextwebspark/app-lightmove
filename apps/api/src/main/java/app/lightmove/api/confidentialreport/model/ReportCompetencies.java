package app.lightmove.api.confidentialreport.model;

import java.math.BigDecimal;
import java.util.List;

/** The competency assessment: a line on how it was scored, and each group with its competencies. */
public record ReportCompetencies(String intro, List<ReportCompetencyGroup> groups) {

    public ReportCompetencies {
        groups = List.copyOf(groups);
    }

    /** The overall score out of 100: every group's points added up. */
    public BigDecimal overall() {
        return groups.stream().map(ReportCompetencyGroup::points).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
