package app.lightmove.api.publicapi.capability;

/** A changed record as the caller now reads it, and the row version a REST answer sends as its ETag. */
public record Versioned<T>(T value, long version) {

    public String etag() {
        return "\"" + version + "\"";
    }
}
