package app.lightmove.api.core.audit.constant;

/**
 * Project-domain audit events: the mandate, its positions, and its strategy. See
 * {@link AuditEventType} for why the ledger's event set is split this way.
 */
public enum ProjectEventType implements AuditEventType {

    PROJECT_CREATED,
    PROJECT_UPDATED,
    PROJECT_TEAM_CHANGED,
    PROJECT_ARCHIVED,
    PROJECT_RESTORED,

    CLIENT_CREATED,
    CLIENT_UPDATED,
    CLIENT_ARCHIVED,
    CLIENT_RESTORED,
    CLIENT_REP_INVITED,
    CLIENT_REP_ACCEPTED,

    POSITION_UPDATED,
    POSITION_TEMPLATE_APPLIED,
    POSITION_PUBLISHED,
    POSITION_PUBLICATION_WITHDRAWN,
    POSITION_DOCUMENT_ATTACHED,
    POSITION_DOCUMENT_REMOVED,
    POSITION_DOCUMENT_EXTRACTED,

    STRATEGY_UPDATED,
    STRATEGY_SEARCH_SAVED,
    STRATEGY_SEARCH_RENAMED,
    STRATEGY_SEARCH_FILTER_UPDATED,
    STRATEGY_SEARCH_VISIBILITY_CHANGED,
    STRATEGY_SEARCH_DELETED,

    TRIAGE_COMPANY_ADDED,
    TRIAGE_COMPANY_CAPTURED,
    TRIAGE_COMPANY_MOVED,
    TRIAGE_COMPANY_EDITED,
    TRIAGE_COMPANY_REMOVED,
    COMPANY_NOTE_ADDED,
    COMPANY_NOTE_EDITED,
    COMPANY_NOTE_REMOVED,
    COMPANY_NOTE_RESTORED,
    COMPANY_NOTE_PINNED,
    TRIAGE_BULK_ADDED,

    CANDIDATE_ADDED,
    CANDIDATE_UPDATED,
    CANDIDATE_REMOVED,
    CANDIDATE_CONTACT_LOOKED_UP,
    CANDIDATE_AI_ENRICH_REQUESTED,
    CANDIDATE_ASSESSMENT_SAVED,
    CANDIDATE_ASSESSMENT_REVIEWED,
    /** Says whether a CV was chosen and whether the model may read it: a CV sent out is a CV out of the app. */
    CONFIDENTIAL_REPORT_REQUESTED,
    CONFIDENTIAL_REPORT_CREATED,
    /** A draft drawn as a PDF and downloaded, unsaved: the person's data left the app though nothing was filed. */
    CONFIDENTIAL_REPORT_PREVIEWED,
    CONFIDENTIAL_REPORT_DISCARDED,
    RANKING_SCENARIO_SAVED,
    RANKING_SCENARIO_CLEARED,
    PERSON_NOTE_ADDED,
    PERSON_NOTE_EDITED,
    PERSON_NOTE_REMOVED,
    PERSON_NOTE_RESTORED,
    PERSON_NOTE_PINNED,
    PERSON_DOCUMENT_ADDED,
    PERSON_DOCUMENT_VERSION_ADDED,
    PERSON_DOCUMENT_UPDATED,
    PERSON_DOCUMENT_REMOVED,
    PERSON_DOCUMENT_VERSION_REMOVED,
    /** A CV leaving as a file is not the same act as reading the drawer, so every download is recorded. */
    PERSON_DOCUMENT_DOWNLOADED,
    /** A person's document attached to an email that went: it left the app as surely as a download. */
    PERSON_DOCUMENT_SENT,
    PERSON_OWNER_CHANGED,
    PERSON_TAGGED,
    PERSON_UNTAGGED,
    PERSON_DO_NOT_CONTACT_SET,
    PERSON_DO_NOT_CONTACT_CLEARED,
    /** Restriction of processing set or lifted. Recorded by id; the reason stays on the person. */
    PERSON_PROCESSING_RESTRICTED,
    PERSON_PROCESSING_RESTRICTION_LIFTED,
    PEOPLE_MAPPED_FROM_POOL,
    CANDIDATE_TAG_CREATED,
    CANDIDATE_TAG_UPDATED,
    /** The suppression list: a key no door may file again, added or lifted. Never names the key. */
    PERSON_SUPPRESSION_ADDED,
    PERSON_SUPPRESSION_REMOVED,
    /** A person and everything held about them, deleted for good. Recorded by id and counts, never a name. */
    PERSON_ERASED,
    /** Candidate retention: an admin kept someone due for deletion for another period. Recorded by id. */
    PERSON_RETENTION_KEPT,
    /** Everything held on a person left as one zip, to answer their subject access request (#919). Counts only. */
    PERSON_SUBJECT_ACCESS_EXPORTED,
    /** A person's lawful basis recorded or put back on the workspace's default (#923). Records the basis only. */
    PERSON_LAWFUL_BASIS_CHANGED,
    /** A privacy notice sent to a person, or a colleague recording they were told another way. By id. */
    PERSON_PRIVACY_NOTICE_SENT,
    PERSON_PRIVACY_NOTICE_MARKED,
    /** The mail provider refused a privacy notice after it was recorded; the person is no longer marked told by it. */
    PERSON_PRIVACY_NOTICE_FAILED,
    /** From the person's own privacy page, with no signed-in actor: an objection, or a copy or deletion asked for. */
    PERSON_OBJECTED,
    PERSON_PRIVACY_REQUESTED,
    /** An admin logged a privacy request that came by email, phone or letter, or marked one answered. By id. */
    PERSON_PRIVACY_REQUEST_LOGGED,
    PERSON_PRIVACY_REQUEST_ANSWERED,
    PERSON_OPTED_OUT,
    /** A colleague recorded the person's objection (B16): do not contact and the suppression list, as the page does. */
    PERSON_OBJECTION_RECORDED,
    /** Consent asked for (#1267), refused by the mail provider, answered on the page, or recorded by a colleague. By id. */
    PERSON_CONSENT_REQUESTED,
    PERSON_CONSENT_REQUEST_FAILED,
    PERSON_CONSENT_ANSWERED,
    PERSON_CONSENT_RECORDED,

    /** The Pipeline page's three working facts: the team's manual order, the next action, client visibility. */
    CANDIDATE_PIPELINE_REORDERED,
    CANDIDATE_NEXT_ACTION_SET,
    CANDIDATE_CLIENT_VISIBILITY_CHANGED,

    /** A task on an executive: filed, changed (reassigned, rescheduled, completed, reopened) or cancelled. */
    TASK_CREATED,
    TASK_UPDATED,
    TASK_CANCELLED,
    TASK_PRESET_CREATED,
    TASK_PRESET_UPDATED,
    TASK_PRESETS_REORDERED,
    TASK_RULES_CHANGED,
    EXECUTIVE_SOURCING_REQUESTED,
    EXECUTIVE_SOURCING_COMPLETED,
    EXECUTIVE_SOURCING_ADDED,

    /** A page of Strategy's people search, recorded because a page not already cached is bought. */
    PEOPLE_SEARCH_PAGE_FETCHED,

    CUSTOM_COLUMN_DEFINED,
    CUSTOM_COLUMN_UPDATED,
    CUSTOM_COLUMN_REORDERED,
    CUSTOM_COLUMN_REMOVED,

    SPREADSHEET_IMPORTED,

    COMPANIES_EXPORTED,
    CANDIDATES_EXPORTED,
    CONSENT_REGISTER_EXPORTED,

    /** Rows read through an API key: data leaving the product, recorded as an export is. */
    PUBLIC_API_READ,

    /** One MCP tool call, from an AI client's token or an opted-in key: what it read, never its arguments. */
    MCP_TOOL_CALL,

    /** One capability called through the public API or MCP, refused or not: who, through which credential, never the arguments. */
    CAPABILITY_CALL,

    /** An admin's webhook endpoints: added, changed, deleted, its secret rotated, or switched off after failing. */
    WEBHOOK_ENDPOINT_CREATED,
    WEBHOOK_ENDPOINT_UPDATED,
    WEBHOOK_ENDPOINT_DELETED,
    WEBHOOK_SECRET_ROTATED,
    WEBHOOK_ENDPOINT_DISABLED,

    OUTREACH_SEQUENCE_CREATED,
    OUTREACH_SEQUENCE_UPDATED,
    OUTREACH_SEQUENCE_DELETED,

    /** One person put on a sequence; nothing is sent by this alone. */
    OUTREACH_ENROLLED,

    /** One email of a sequence went from the sender's mailbox; the actor is the sender, the dispatcher sent it. */
    OUTREACH_EMAIL_SENT,

    /** The person answered: which reply it was, never what it says (that is the conversation's, staff-only). */
    OUTREACH_REPLIED,
    OUTREACH_BOUNCED,

    /** A sequence ended short — by a consultant's Stop, or by the send-time re-check. */
    OUTREACH_STOPPED,

    /** A consultant's own email to an executive, written and waiting to go; never its words. */
    OUTREACH_MESSAGE_SCHEDULED,
    OUTREACH_MESSAGE_SENT,
    /** It did not go, and will not: a send is never retried. */
    OUTREACH_MESSAGE_FAILED,
    OUTREACH_MESSAGE_CANCELLED,
    /** A file an email carried, opened again from the conversation. */
    OUTREACH_ATTACHMENT_DOWNLOADED,

    /** A call booked with an executive from a consultant's own calendar. */
    OUTREACH_MEETING_BOOKED,

    /** A call booked in Uncava, moved or cancelled from the consultant's own calendar. */
    OUTREACH_MEETING_RESCHEDULED,
    OUTREACH_MEETING_CANCELLED,

    /** A Recall.ai Notetaker sent into a call or called back from it; a call's audio then reaches a third party. */
    NOTETAKER_SCHEDULED,
    NOTETAKER_CANCELLED,
    /** A scheduled Notetaker brought in at once, or one asked to leave a call early so its notes are filed now. */
    NOTETAKER_JOINED_NOW,
    NOTETAKER_ENDED_EARLY,
    /** A Notetaker's transcript summarised by the model and filed as a Meeting note. */
    NOTETAKER_NOTE_FILED,
    /** A call's recording downloaded by the consultant who sent the Notetaker. */
    NOTETAKER_RECORDING_DOWNLOADED,
    /** Suggest changes asked the model to read a call's transcript against the person's record. */
    NOTETAKER_SUGGESTIONS_ASKED,
    /** A change the call suggested, applied or skipped by a researcher; the fields are named, never valued. */
    NOTETAKER_SUGGESTION_APPLIED,
    NOTETAKER_SUGGESTION_SKIPPED,

    /** Prepare questions: the model drafted an interview plan for a call, or a consultant saved their edits to one. */
    INTERVIEW_PLAN_DRAFTED,
    INTERVIEW_PLAN_SAVED,
    /** The live copilot switched on or off for a call before its bot joined, stopped during it, or opened by someone. */
    NOTETAKER_COPILOT_ENABLED,
    NOTETAKER_COPILOT_DISABLED,
    NOTETAKER_COPILOT_STOPPED,
    NOTETAKER_COPILOT_OPENED,

    /** Openers drafted by the model for a review — recorded because it spends model money. */
    OUTREACH_OPENERS_DRAFTED,

    /** A question answered by the assistant — recorded because it spends model and vendor money. */
    ASSISTANT_ASKED;

    @Override
    public String code() {
        return name();
    }
}
