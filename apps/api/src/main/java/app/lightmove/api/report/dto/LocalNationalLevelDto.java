package app.lightmove.api.report.dto;

import java.util.List;

/** One level's local-national split, or the fold of {@code foldedLevels}, each too small to show alone. */
public record LocalNationalLevelDto(String level, LocalNationalSplitDto split, List<String> foldedLevels) {}
