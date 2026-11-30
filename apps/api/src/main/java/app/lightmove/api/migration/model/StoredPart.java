package app.lightmove.api.migration.model;

/** One recorded part of an upload: its number, its size and where its bytes are stored. */
public record StoredPart(int partNumber, int sizeBytes, String storageKey) {
}
