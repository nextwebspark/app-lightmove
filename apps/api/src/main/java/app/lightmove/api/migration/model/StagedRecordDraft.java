package app.lightmove.api.migration.model;

/** One record of a checked bundle, as it goes into staging: its entity, source id, line and the record as JSON. */
public record StagedRecordDraft(String entity, String sourceId, long line, String payload) {
}
