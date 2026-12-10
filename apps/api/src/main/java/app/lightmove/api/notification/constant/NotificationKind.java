package app.lightmove.api.notification.constant;

import app.lightmove.api.common.constant.ApiValueEnum;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

/**
 * What a bell row says happened. {@code preference} is the setting that governs it; only an assignment and a
 * mention are ever emailed on their own — the rest wait for the digest.
 */
@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
public enum NotificationKind implements ApiValueEnum {

    TASK_ASSIGNED("task_assigned", NotificationPreferenceKind.TASK_ASSIGNED, true),
    TASK_DUE_SOON("task_due_soon", NotificationPreferenceKind.TASK_DUE, false),
    TASK_OVERDUE("task_overdue", NotificationPreferenceKind.TASK_DUE, false),
    MENTIONED("mentioned", NotificationPreferenceKind.MENTIONED, true),
    OUTREACH_REPLIED("outreach_replied", NotificationPreferenceKind.OUTREACH_REPLIED, false),
    OUTREACH_BOUNCED("outreach_bounced", NotificationPreferenceKind.OUTREACH_BOUNCED, false),
    CALL_BOOKED("call_booked", NotificationPreferenceKind.CALL_BOOKED, false),
    ADDED_TO_TEAM("added_to_team", NotificationPreferenceKind.ADDED_TO_TEAM, false),
    TASKS_MOVED("tasks_moved", NotificationPreferenceKind.TASKS_MOVED, false),
    /** From a person's privacy page (#923), to every admin: each has a month's deadline, so each is emailed. */
    COPY_REQUESTED("copy_requested", NotificationPreferenceKind.PRIVACY_REQUEST, true),
    DELETION_REQUESTED("deletion_requested", NotificationPreferenceKind.PRIVACY_REQUEST, true),
    PERSON_OBJECTED("person_objected", NotificationPreferenceKind.PRIVACY_REQUEST, true),
    /** A week before a privacy request is due, to every admin, once. */
    PRIVACY_REQUEST_DUE("privacy_request_due", NotificationPreferenceKind.PRIVACY_REQUEST, true),
    /** To the person's owner, else whoever sent the email they opted out of; their runs have already stopped. */
    CANDIDATE_OPTED_OUT("candidate_opted_out", NotificationPreferenceKind.OUTREACH_BOUNCED, false),
    /** A person answered a consent request on their page (#1267): to whoever asked, else their owner, as a reply is. */
    CONSENT_ANSWERED("consent_answered", NotificationPreferenceKind.OUTREACH_REPLIED, false);

    private final String value;
    private final NotificationPreferenceKind preference;
    private final boolean emailable;
}
