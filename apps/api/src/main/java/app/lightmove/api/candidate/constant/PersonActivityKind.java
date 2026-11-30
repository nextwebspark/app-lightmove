package app.lightmove.api.candidate.constant;

import java.util.Arrays;
import java.util.List;
import java.util.Set;

/**
 * What happened to a person, as one line of their timeline. Stored by name and held to the same list
 * by V91's CHECK constraint, so a kind added here needs a migration beside it.
 */
public enum PersonActivityKind {

    /** First seen: a mandate brought someone the workspace did not yet know. */
    ADDED_TO_POOL,

    /** A mandate took on someone already known, rather than duplicating them. */
    MAPPED,

    /** A mandate let the person go; the person stays with the workspace. */
    UNMAPPED,

    STATUS_CHANGED,

    /** A different reason, or note, for someone already out of process (V228). */
    EXIT_REASON_CHANGED,

    /** Moved to another Companies stage, on their own or carried by their company's move (#903). */
    TRIAGE_STATUS_CHANGED,

    PROFILE_EDITED,
    CONTACTS_EDITED,

    /** A contact lookup answered — found, or recorded that there was nothing to find. */
    CONTACT_FOUND,

    /** A vendor's research filled in the profile. */
    RESEARCHED,

    /** The AI proposed background or drafted the assessment against a mandate's brief; {@code scope} says which. */
    AI_ASSESSED,

    /** The line carries the note's id, never its text: deleting a note must take the words with it. */
    NOTE_ADDED,
    /** No longer written or read: a note's one line shows it as it stands, and the audit trail keeps each edit. */
    NOTE_EDITED,
    NOTE_REMOVED,
    NOTE_RESTORED,

    /** The line carries the tag's id and its label as it was spelled then; the read prefers today's. */
    TAGGED,
    UNTAGGED,

    /** Who keeps the relationship; the line names the new owner, or none when it was cleared. */
    OWNER_CHANGED,

    DO_NOT_CONTACT_SET,
    DO_NOT_CONTACT_CLEARED,

    /** Restriction of processing (GDPR Art. 18), set with a reason or lifted; the line never quotes the reason. */
    PROCESSING_RESTRICTED,
    PROCESSING_RESTRICTION_LIFTED,

    /** Put on an outreach sequence; the line names the sequence. Nothing is sent by this alone. */
    OUTREACH_ENROLLED,

    /** One email of a sequence went; the line names the sequence and the step, never the email. */
    EMAIL_SENT,

    /** The person answered a sequence. The reply itself stays in the sender's inbox. */
    EMAIL_REPLIED,

    /** A sequence ended short of its last step; the line carries why. */
    OUTREACH_STOPPED,

    /** A call was booked with the person; the line carries when, and whether they booked it themselves. */
    MEETING_BOOKED,

    /** A call booked in Uncava was moved; the line carries the old and the new time. */
    MEETING_RESCHEDULED,

    /** A call booked in Uncava was cancelled; the line carries when it was to be. */
    MEETING_CANCELLED,

    /** The line carries the document's id and version, never its name: the read names it while it exists. */
    DOCUMENT_ADDED,
    DOCUMENT_VERSION_ADDED,
    DOCUMENT_REMOVED,
    DOCUMENT_VERSION_REMOVED,

    /** V132's free-text next action; no longer written since V133 made a next action a task. */
    NEXT_ACTION_SET,
    CLIENT_VISIBILITY_CHANGED,

    /** The line carries the task's id, title and kind as they were, and who holds it. */
    TASK_CREATED,
    TASK_COMPLETED,
    TASK_REOPENED,

    /** The line names who held the task before and who holds it now. */
    TASK_REASSIGNED,
    TASK_CANCELLED,

    /** A consultant marked their assessment against a mandate's brief reviewed. A draft save writes no line. */
    ASSESSMENT_REVIEWED,

    /**
     * A researcher applied a change a recorded call suggested; {@code reverted} marks an undo, written only while the
     * review offered one. The line names the fields and the call, never the values.
     */
    UPDATED_FROM_CALL,

    /** A colleague recorded a lawful basis for the person, or put them back on the workspace's default (#923). */
    LAWFUL_BASIS_CHANGED,

    /** The person was sent a privacy notice; {@code channel} says how. Never the address it went to. */
    PRIVACY_NOTICE_SENT,

    /** A colleague recorded that the person was told another way; {@code notifiedOn} is the day they named. */
    PRIVACY_NOTICE_MARKED,

    /** The mail provider refused a privacy notice; the person is back to how they were last told (V219). */
    PRIVACY_NOTICE_FAILED,

    /** The person objected from the public privacy page: do not contact is set and they are suppressed. */
    PRIVACY_OBJECTED,

    /** The person asked for a copy of their data, or for its deletion, from the public privacy page. */
    PRIVACY_REQUEST_RECEIVED,

    PRIVACY_OPTED_OUT,

    /** A colleague recorded that the person objected when contacted: the same stop as the page's, with an actor. */
    OBJECTION_RECORDED,

    /** The person was asked for consent (#1267); {@code purposes} names what, {@code renewal} a renewal. */
    CONSENT_REQUESTED,

    /** The mail provider refused a consent request; the request is undone (#1267). */
    CONSENT_REQUEST_FAILED,

    /** An answer, from the person's page or recorded by a colleague; {@code purpose}, {@code status}, {@code via}. */
    CONSENT_ANSWERED,

    /** A request nobody answered closed, or a consent passed its date; nothing else changed. */
    CONSENT_EXPIRED;

    /** Kinds still on old rows that no read shows. */
    public static final Set<PersonActivityKind> RETIRED = Set.of(NOTE_EDITED);

    /** The kinds a consent line writes: asking is not a touch, so none of them keeps a person (#1267, #1475). */
    public static List<String> consentKinds() {
        return Arrays.stream(values()).map(Enum::name).filter(kind -> kind.startsWith("CONSENT_")).toList();
    }
}
