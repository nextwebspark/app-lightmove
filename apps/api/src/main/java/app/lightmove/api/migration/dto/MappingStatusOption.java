package app.lightmove.api.migration.dto;

import java.util.List;

/** A status a source status can come in as, with the reasons for leaving it offers: one must be chosen if any. */
public record MappingStatusOption(String key, String label, boolean outOfProcess, List<MappingReasonOption> reasons) {
}
