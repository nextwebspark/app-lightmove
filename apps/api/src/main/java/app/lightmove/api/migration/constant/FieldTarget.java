package app.lightmove.api.migration.constant;

/**
 * Where a person's field with no place of its own in the bundle comes in. {@code KEEP} leaves it in the record only, so
 * nothing is lost; a custom field on a person has no home yet (F11).
 */
public enum FieldTarget {
    KEEP,
    HEADLINE,
    TITLE,
    COMPANY,
    EMAIL,
    PHONE,
    LINKEDIN,
    LOCATION,
    SUMMARY
}
