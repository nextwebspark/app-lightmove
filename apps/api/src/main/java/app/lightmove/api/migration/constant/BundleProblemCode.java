package app.lightmove.api.migration.constant;

/** What is wrong with a migration bundle, at a place in it. Never the offending value: bundles hold personal data. */
public enum BundleProblemCode {
    NOT_A_BUNDLE,
    UNSAFE_PATH,
    DUPLICATE_ENTRY,
    MISSING_MANIFEST,
    MANIFEST_TOO_LARGE,
    UNKNOWN_ENTITY,
    MISSING_FILE,
    COUNT_MISMATCH,
    NOT_JSON,
    LINE_TOO_LONG,
    MISSING_FIELD,
    UNKNOWN_FIELD,
    WRONG_TYPE,
    NOT_ALLOWED_VALUE,
    TOO_SHORT,
    TOO_LONG,
    BAD_FORMAT,
    DUPLICATE_ID,
    UNRESOLVED_REFERENCE,
    MISSING_ATTACHMENT,
    ATTACHMENT_SIZE_MISMATCH,
    ATTACHMENT_CHECKSUM_MISMATCH
}
