package app.lightmove.api.confidentialreport.model;

import java.math.BigDecimal;
import java.util.List;

/** The competency assessment: a line on how it was scored, the overall score out of 100, and each group. */
public record ReportCompetencies(String intro, BigDecimal overall, List<ReportCompetencyGroup> groups) {

    public ReportCompetencies {
        groups = List.copyOf(groups);
    }
}
