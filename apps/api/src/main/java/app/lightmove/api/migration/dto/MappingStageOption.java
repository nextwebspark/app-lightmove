package app.lightmove.api.migration.dto;

import java.util.List;

/** One of the firm's live stages and its live statuses, as the Stages tab groups them. */
public record MappingStageOption(String key, String label, List<MappingStatusOption> statuses) {
}
