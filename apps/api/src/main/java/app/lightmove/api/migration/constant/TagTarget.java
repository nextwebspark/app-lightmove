package app.lightmove.api.migration.constant;

/** A source tag onto one of the firm's own (by label), a new one made from its name at load, or none. */
public enum TagTarget {
    EXISTING,
    NEW,
    SKIP
}
