package app.lightmove.api.confidentialreport.model;

import java.math.BigDecimal;
import java.util.List;

/** The competency assessment: the overall score out of 100, and each group. */
public record ReportCompetencies(BigDecimal overall, List<ReportCompetencyGroup> groups) {

    public ReportCompetencies {
        groups = List.copyOf(groups);
    }
}
