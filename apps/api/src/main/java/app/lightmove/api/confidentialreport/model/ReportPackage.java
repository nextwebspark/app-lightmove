package app.lightmove.api.confidentialreport.model;

import java.util.stream.Stream;

/**
 * What the candidate is paid and what a move would take, annual figures in one currency as they stated them: null is
 * not known, never nought. {@code note} is a line under both, in the consultant's words.
 */
public record ReportPackage(String currency, Long baseSalary, Long bonus, Long allowances, Long longTermIncentive,
                            Long expectedBaseSalary, Long expectedTotalPackage, String note) {

    public boolean holdsCurrent() {
        return Stream.of(baseSalary, bonus, allowances, longTermIncentive).anyMatch(figure -> figure != null);
    }

    public boolean holdsExpected() {
        return expectedBaseSalary != null || expectedTotalPackage != null;
    }

    /** The current figures added up, those not known left out. */
    public long currentTotal() {
        return Stream.of(baseSalary, bonus, allowances, longTermIncentive).filter(figure -> figure != null)
                .mapToLong(Long::longValue).sum();
    }
}
