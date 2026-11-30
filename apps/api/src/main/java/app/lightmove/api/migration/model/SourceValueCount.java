package app.lightmove.api.migration.model;

/** A value staged records hold, and how many hold it. */
public record SourceValueCount(String value, long count) {
}
