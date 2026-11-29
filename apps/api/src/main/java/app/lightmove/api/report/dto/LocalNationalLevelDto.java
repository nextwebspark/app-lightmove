package app.lightmove.api.report.dto;

/** One seniority level's local-national split, which the localisation feasibility checker reads. */
public record LocalNationalLevelDto(String level, LocalNationalSplitDto split) {}
