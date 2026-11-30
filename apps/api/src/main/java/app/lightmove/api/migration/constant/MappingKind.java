package app.lightmove.api.migration.constant;

/** What a mapping row answers for: a source status, a source user, a source tag, or a field kept in {@code extra}. */
public enum MappingKind {
    STAGE,
    USER,
    TAG,
    FIELD
}
