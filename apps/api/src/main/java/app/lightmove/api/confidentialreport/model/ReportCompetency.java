package app.lightmove.api.confidentialreport.model;

import java.math.BigDecimal;

/**
 * One competency of the position's brief, its weight within its group in percent, and its score out of ten — null
 * where the assessment has not scored it.
 */
public record ReportCompetency(String name, int weightPercent, BigDecimal score) {}
