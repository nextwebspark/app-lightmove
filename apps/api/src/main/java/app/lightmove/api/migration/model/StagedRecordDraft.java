package app.lightmove.api.migration.model;

/** One record of a checked bundle on its way into staging, as JSON. */
public record StagedRecordDraft(String entity, String sourceId, long line, String payload) {
}
