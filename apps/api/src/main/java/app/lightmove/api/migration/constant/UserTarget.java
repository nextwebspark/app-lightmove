package app.lightmove.api.migration.constant;

/**
 * Who a source user's work is written as: a member of the firm, a former colleague (a placeholder that never signs in,
 * F3), or nobody named, which writes it as the migration's own account.
 */
public enum UserTarget {
    MEMBER,
    FORMER_COLLEAGUE,
    UNNAMED
}
