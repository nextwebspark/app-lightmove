package app.lightmove.api.core.audit.constant;

/**
 * Tenancy audit events: the workspace itself, its membership and its own role templates. See
 * {@link AuditEventType} for why the ledger's event set is split this way.
 */
public enum WorkspaceEventType implements AuditEventType {

    WORKSPACE_CREATED,
    WORKSPACE_UPDATED,
    /** An admin accepted a version of the data processing agreement the workspace had not (#1332). */
    WORKSPACE_DPA_ACCEPTED,
    WORKSPACE_DELETED,
    /** Everything a deleted workspace held is gone, past its grace period; the certificate names counts, no one. */
    WORKSPACE_PURGED,
    /** A platform admin brought a deleted workspace back within its grace period. */
    WORKSPACE_RESTORED,
    WORKSPACE_EXPORT_STARTED,
    WORKSPACE_EXPORT_DOWNLOADED,

    MEMBER_INVITED,
    INVITATION_ACCEPTED,
    INVITATION_REVOKED,
    INVITATION_EMAIL_FAILED,

    MEMBER_ROLE_CHANGED,
    MEMBER_REMOVED,

    POSITION_TEMPLATE_CREATED,
    POSITION_TEMPLATE_CUSTOMISED,
    POSITION_TEMPLATE_UPDATED,
    POSITION_TEMPLATE_RESET,
    POSITION_TEMPLATE_DELETED,
    POSITION_TEMPLATE_HIDDEN,
    POSITION_TEMPLATE_SHOWN,
    POSITION_TEMPLATES_IMPORTED,

    /** Standard's branding: {@code kind} says which — the colours and credit line, or the print logo set or removed. */
    REPORT_BRANDING_UPDATED,
    /** An uploaded report template: {@code kind} says which — uploaded, file replaced, published, deleted. */
    REPORT_TEMPLATE_CHANGED,
    /** The template new confidential reports start in; {@code templateId} absent is Standard. */
    REPORT_TEMPLATE_DEFAULT_SET,

    MAILBOX_CONNECTED,
    MAILBOX_DISCONNECTED,
    /** Written until V148 made the time zone the profile's ({@code PROFILE_UPDATED} now); kept so older rows read. */
    MAILBOX_TIME_ZONE_CHANGED,

    ZOOM_CONNECTED,
    ZOOM_DISCONNECTED,

    API_KEY_CREATED,
    API_KEY_REVOKED,

    OAUTH_GRANT_CREATED,
    OAUTH_GRANT_REVOKED,
    OAUTH_TOKEN_REFRESHED,
    OAUTH_CLIENT_REGISTERED,

    FAIR_USE_REACHED,
    CREDIT_BALANCE_DRIFT,

    BILLING_CHECKOUT_STARTED,
    BILLING_PORTAL_OPENED,
    SUBSCRIPTION_CHANGED,
    CREDITS_PURCHASED,
    SEAT_ADDED,
    SEAT_REMOVED,

    /** A shared email template's changes; a personal one is unaudited, like a signature. */
    EMAIL_TEMPLATE_SHARED,
    EMAIL_TEMPLATE_UNSHARED,
    EMAIL_TEMPLATE_UPDATED,
    EMAIL_TEMPLATE_DELETED,

    /** An admin took the workspace's audit log as a file: the read that is itself an export. */
    AUDIT_LOG_EXPORTED,

    /** An admin objected to a sub-processor change Uncava announced, or changed the workspace's objection. */
    SUBPROCESSOR_OBJECTION_RECORDED;

    @Override
    public String code() {
        return name();
    }
}
