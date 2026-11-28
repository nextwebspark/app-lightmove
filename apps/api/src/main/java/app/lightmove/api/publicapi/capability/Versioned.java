package app.lightmove.api.publicapi.capability;

/** A changed record as the caller now reads it, and the row version a REST answer sends as its ETag. */
public record Versioned<T>(T value, long version) {

    /** The JSON names an idempotent replay stores this under, read back by the route that answers it. */
    public static final String VALUE = "value";
    public static final String VERSION = "version";

    public String etag() {
        return etagOf(version);
    }

    public static String etagOf(long version) {
        return "\"" + version + "\"";
    }
}
