package app.lightmove.api.candidate.constant;

import app.lightmove.api.core.audit.constant.ProjectEventType;

/**
 * The door a person's objection to contact came through (B16), stored as {@code do_not_contact_source}, and how the
 * consent register records the yes it withdraws: their own answer from the page or their inbox, or the team's record.
 */
public enum ContactStopKind {

    OBJECTED_ON_PRIVACY_PAGE("Objected through their privacy page", PersonActivityKind.PRIVACY_OBJECTED,
            ProjectEventType.PERSON_OBJECTED, ConsentEventAction.ANSWERED, ConsentEventVia.PAGE,
            ConsentChannel.PRIVACY_PAGE),
    OPTED_OUT_BY_EMAIL("Opted out by email", PersonActivityKind.PRIVACY_OPTED_OUT, ProjectEventType.PERSON_OPTED_OUT,
            ConsentEventAction.ANSWERED, ConsentEventVia.PAGE, ConsentChannel.EMAIL),
    RECORDED_BY_TEAM("Objected when contacted, recorded by the team", PersonActivityKind.OBJECTION_RECORDED,
            ProjectEventType.PERSON_OBJECTION_RECORDED, ConsentEventAction.RECORDED, ConsentEventVia.BY_HAND, null);

    private final String doNotContactReason;
    private final PersonActivityKind activityKind;
    private final ProjectEventType auditType;
    private final ConsentEventAction withdrawalAction;
    private final ConsentEventVia withdrawalVia;
    private final ConsentChannel withdrawalChannel;

    ContactStopKind(String doNotContactReason, PersonActivityKind activityKind, ProjectEventType auditType,
                    ConsentEventAction withdrawalAction, ConsentEventVia withdrawalVia,
                    ConsentChannel withdrawalChannel) {
        this.doNotContactReason = doNotContactReason;
        this.activityKind = activityKind;
        this.auditType = auditType;
        this.withdrawalAction = withdrawalAction;
        this.withdrawalVia = withdrawalVia;
        this.withdrawalChannel = withdrawalChannel;
    }

    public ConsentEventAction withdrawalAction() {
        return withdrawalAction;
    }

    public ConsentEventVia withdrawalVia() {
        return withdrawalVia;
    }

    /** Null for the team's record: only the objection was heard, not how. */
    public ConsentChannel withdrawalChannel() {
        return withdrawalChannel;
    }

    public String doNotContactReason() {
        return doNotContactReason;
    }

    public PersonActivityKind activityKind() {
        return activityKind;
    }

    public ProjectEventType auditType() {
        return auditType;
    }
}
