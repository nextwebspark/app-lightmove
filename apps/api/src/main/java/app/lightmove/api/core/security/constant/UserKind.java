package app.lightmove.api.core.security.constant;

/**
 * Whether an account is a person's; a workspace key's own service account (V251); or a placeholder for the author of
 * migrated records who never joined (V262). Nothing signs in as either of the last two.
 */
public enum UserKind {
    PERSON,
    SERVICE,
    FORMER_COLLEAGUE
}
