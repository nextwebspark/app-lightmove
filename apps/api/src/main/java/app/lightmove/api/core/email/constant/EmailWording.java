package app.lightmove.api.core.email.constant;

import org.jspecify.annotations.Nullable;

/**
 * Every sentence of a system email a super admin may reword in Platform → Wording, with the text this release ships;
 * {@code wording/email.catalogue.json} is written from it. Button labels, the frame, and the privacy and consent emails
 * stay in code: the screens show those word for word, and they speak for the firm.
 */
public enum EmailWording {

    VERIFICATION_SUBJECT("emails.verification.subject", "Email confirmation",
            "Confirm your Uncava email", Limit.LINE),
    VERIFICATION_HEADING("emails.verification.heading", "Email confirmation",
            "Confirm your email", Limit.LINE),
    VERIFICATION_BODY("emails.verification.body", "Email confirmation",
            "Hi {firstName} — confirm this address to carry on setting up your Uncava account. You will be signed "
                + "in and taken straight to the next step."),
    VERIFICATION_NOTE("emails.verification.note", "Email confirmation",
            "This link expires in 24 hours. If you didn't create a Uncava account, ignore this email — no account "
                + "will be activated."),
    PASSWORD_RESET_SUBJECT("emails.passwordReset.subject", "Password reset",
            "Reset your Uncava password", Limit.LINE),
    PASSWORD_RESET_HEADING("emails.passwordReset.heading", "Password reset",
            "Reset your password", Limit.LINE),
    PASSWORD_RESET_BODY("emails.passwordReset.body", "Password reset",
            "Hi {firstName} — we received a request to reset your Uncava password."),
    PASSWORD_RESET_NOTE("emails.passwordReset.note", "Password reset",
            "This link expires in 30 minutes and can be used once. If you didn't request this, ignore this email — "
                + "your password is unchanged."),
    ACCOUNT_LOCKED_SUBJECT("emails.accountLocked.subject", "Account locked",
            "Your Uncava account is temporarily locked", Limit.LINE),
    ACCOUNT_LOCKED_HEADING("emails.accountLocked.heading", "Account locked",
            "Your account is temporarily locked", Limit.LINE),
    ACCOUNT_LOCKED_BODY("emails.accountLocked.body", "Account locked",
            "Hi {firstName} — too many sign-in attempts failed, so we locked your Uncava account until "
                + "{lockedUntil}. Signing in before then will be refused even with the right password."),
    ACCOUNT_LOCKED_NOTE("emails.accountLocked.note", "Account locked",
            "Resetting your password lifts the lock immediately. If none of these attempts were yours, reset it "
                + "anyway — somebody knows your address and is guessing."),
    PASSWORD_CHANGED_SUBJECT("emails.passwordChanged.subject", "Password changed",
            "Your Uncava password was changed", Limit.LINE),
    PASSWORD_CHANGED_HEADING("emails.passwordChanged.heading", "Password changed",
            "Your password was changed", Limit.LINE),
    PASSWORD_CHANGED_BODY("emails.passwordChanged.body", "Password changed",
            "Hi {firstName} — your Uncava password was just changed, and every other signed-in device was signed "
                + "out."),
    PASSWORD_CHANGED_NOTE("emails.passwordChanged.note", "Password changed",
            "If this was you, nothing more to do. If it was not, reset your password now and tell your workspace "
                + "admin."),
    ACCOUNT_DELETED_SUBJECT("emails.accountDeleted.subject", "Account deleted",
            "Your Uncava account was deleted", Limit.LINE),
    ACCOUNT_DELETED_HEADING("emails.accountDeleted.heading", "Account deleted",
            "Your account was deleted", Limit.LINE),
    ACCOUNT_DELETED_BODY("emails.accountDeleted.body", "Account deleted",
            "Hi {firstName} — your Uncava account was deleted. You left every workspace you were in, and your "
                + "sign-in, sessions, API keys and connected AI apps are gone."),
    ACCOUNT_DELETED_NOTE("emails.accountDeleted.note", "Account deleted",
            "What you added inside a workspace stays with that workspace. If you didn't delete your account, tell "
                + "your workspace admin."),
    TWO_FACTOR_ON_SUBJECT("emails.twoFactorOn.subject", "Two-factor on",
            "Two-factor authentication is on for your Uncava account", Limit.LINE),
    TWO_FACTOR_ON_HEADING("emails.twoFactorOn.heading", "Two-factor on",
            "Two-factor authentication is on", Limit.LINE),
    TWO_FACTOR_ON_BODY("emails.twoFactorOn.body", "Two-factor on",
            "Hi {firstName} — signing in to Uncava now asks for a code from your authenticator app, and every "
                + "other signed-in device was signed out."),
    TWO_FACTOR_ON_NOTE("emails.twoFactorOn.note", "Two-factor on",
            "If this was you, keep your recovery codes somewhere safe. If it was not, reset your password now and "
                + "tell your workspace admin."),
    TWO_FACTOR_OFF_SUBJECT("emails.twoFactorOff.subject", "Two-factor off",
            "Two-factor authentication is off for your Uncava account", Limit.LINE),
    TWO_FACTOR_OFF_HEADING("emails.twoFactorOff.heading", "Two-factor off",
            "Two-factor authentication is off", Limit.LINE),
    TWO_FACTOR_OFF_BODY("emails.twoFactorOff.body", "Two-factor off",
            "Hi {firstName} — signing in to Uncava no longer asks for a code, and every other signed-in device was "
                + "signed out."),
    TWO_FACTOR_OFF_NOTE("emails.twoFactorOff.note", "Two-factor off",
            "If this was you, nothing more to do. If it was not, reset your password now and tell your workspace "
                + "admin."),
    INVITATION_SUBJECT("emails.invitation.subject", "Invitation",
            "{inviterName} invited you to {workspaceName} on Uncava", Limit.LINE),
    INVITATION_HEADING("emails.invitation.heading", "Invitation",
            "{inviterName} invited you to {workspaceName}", Limit.LINE),
    INVITATION_BODY_A("emails.invitation.bodyA", "Invitation",
            "You've been invited to join the {workspaceName} workspace on Uncava as a {role}."),
    INVITATION_BODY_AN("emails.invitation.bodyAn", "Invitation",
            "You've been invited to join the {workspaceName} workspace on Uncava as an {role}."),
    INVITATION_NOTE("emails.invitation.note", "Invitation",
            "This invitation expires in {lifetime}."),
    CLIENT_INVITATION_SUBJECT("emails.clientInvitation.subject", "Client portal invitation",
            "{inviterName} invited you to the {clientName} portal on Uncava", Limit.LINE),
    CLIENT_INVITATION_HEADING("emails.clientInvitation.heading", "Client portal invitation",
            "{inviterName} invited you to the {clientName} portal", Limit.LINE),
    CLIENT_INVITATION_BODY("emails.clientInvitation.body", "Client portal invitation",
            "{workspaceName} works with {clientName} on Uncava and has invited you to follow the searches they are "
                + "running for you. Set a password to open your portal."),
    CLIENT_INVITATION_NOTE("emails.clientInvitation.note", "Client portal invitation",
            "This invitation expires in {lifetime}."),
    REPRESENTATIVE_ADDED_SUBJECT("emails.representativeAdded.subject", "Representative added",
            "You now represent {clientName} on Uncava", Limit.LINE),
    REPRESENTATIVE_ADDED_HEADING("emails.representativeAdded.heading", "Representative added",
            "You now represent {clientName}", Limit.LINE),
    REPRESENTATIVE_ADDED_BODY("emails.representativeAdded.body", "Representative added",
            "Hi {firstName} — {adderName} added you as a representative for {clientName} in the {workspaceName} "
                + "workspace on Uncava. You'll see the mandates you're given access to next time you sign in. "
                + "Nothing to do — your existing login already works."),
    SEARCH_SHARED_SUBJECT("emails.searchShared.subject", "Search shared",
            "The {positionTitle} search was shared with you on Uncava", Limit.LINE),
    SEARCH_SHARED_HEADING("emails.searchShared.heading", "Search shared",
            "A search was shared with you", Limit.LINE),
    SEARCH_SHARED_BODY("emails.searchShared.body", "Search shared",
            "Hi {firstName} — {adderName} gave you access to the {positionTitle} search for {clientName} on "
                + "Uncava. You'll find it in your portal next time you sign in. Nothing to do — your existing "
                + "login already works."),
    ADDED_TO_SEARCH_SUBJECT("emails.addedToSearch.subject", "Added to a search",
            "You were added to the {positionTitle} search on Uncava", Limit.LINE),
    ADDED_TO_SEARCH_HEADING("emails.addedToSearch.heading", "Added to a search",
            "You were added to a search", Limit.LINE),
    ADDED_TO_SEARCH_BODY_A("emails.addedToSearch.bodyA", "Added to a search",
            "Hi {firstName} — {adderName} added you to the {positionTitle} search for {clientName} as a {role}."),
    ADDED_TO_SEARCH_BODY_AN("emails.addedToSearch.bodyAn", "Added to a search",
            "Hi {firstName} — {adderName} added you to the {positionTitle} search for {clientName} as an {role}."),
    ADDED_TO_SEARCH_NOTE("emails.addedToSearch.note", "Added to a search",
            "You'll also find it under your projects next time you sign in."),
    SEARCH_ROLE_CHANGED_SUBJECT("emails.searchRoleChanged.subject", "Role on a search changed",
            "Your role on the {positionTitle} search changed", Limit.LINE),
    SEARCH_ROLE_CHANGED_HEADING("emails.searchRoleChanged.heading", "Role on a search changed",
            "Your role on a search changed", Limit.LINE),
    SEARCH_ROLE_CHANGED_BODY_A("emails.searchRoleChanged.bodyA", "Role on a search changed",
            "Hi {firstName} — {actorName} changed your role on the {positionTitle} search for {clientName}. You "
                + "are now a {role} on it."),
    SEARCH_ROLE_CHANGED_BODY_AN("emails.searchRoleChanged.bodyAn", "Role on a search changed",
            "Hi {firstName} — {actorName} changed your role on the {positionTitle} search for {clientName}. You "
                + "are now an {role} on it."),
    SECRET_EXPIRED_SUBJECT("emails.secretExpiry.expiredSubject", "Client secret expiry",
            "Your {providerName} app's client secret has expired", Limit.LINE),
    SECRET_EXPIRES_TODAY_SUBJECT("emails.secretExpiry.todaySubject", "Client secret expiry",
            "Your {providerName} app's client secret expires today", Limit.LINE),
    SECRET_EXPIRES_SOON_SUBJECT("emails.secretExpiry.soonSubject", "Client secret expiry",
            "Your {providerName} app's client secret expires on {expiresOn}", Limit.LINE),
    SECRET_EXPIRED_HEADING("emails.secretExpiry.expiredHeading", "Client secret expiry",
            "A client secret has expired", Limit.LINE),
    SECRET_EXPIRES_TODAY_HEADING("emails.secretExpiry.todayHeading", "Client secret expiry",
            "A client secret expires today", Limit.LINE),
    SECRET_EXPIRES_SOON_HEADING("emails.secretExpiry.soonHeading", "Client secret expiry",
            "A client secret expires soon", Limit.LINE),
    SECRET_EXPIRED_BODY("emails.secretExpiry.expiredBody", "Client secret expiry",
            "Hi {firstName} — the client secret of {workspaceName}'s own {providerName} app expired on "
                + "{expiresOn}. Mail, calendars and links that go through it stop working until a new secret is "
                + "saved."),
    SECRET_EXPIRES_TODAY_BODY("emails.secretExpiry.todayBody", "Client secret expiry",
            "Hi {firstName} — the client secret of {workspaceName}'s own {providerName} app expires today, "
                + "{expiresOn}. When it does, mail, calendars and links that go through it stop working until a "
                + "new secret is saved."),
    SECRET_EXPIRES_IN_A_DAY_BODY("emails.secretExpiry.oneDayBody", "Client secret expiry",
            "Hi {firstName} — the client secret of {workspaceName}'s own {providerName} app expires on "
                + "{expiresOn}, in 1 day. When it does, mail, calendars and links that go through it stop "
                + "working until a new secret is saved."),
    SECRET_EXPIRES_IN_DAYS_BODY("emails.secretExpiry.daysBody", "Client secret expiry",
            "Hi {firstName} — the client secret of {workspaceName}'s own {providerName} app expires on "
                + "{expiresOn}, in {daysLeft} days. When it does, mail, calendars and links that go through it "
                + "stop working until a new secret is saved."),
    SECRET_EXPIRY_NOTE("emails.secretExpiry.note", "Client secret expiry",
            "Create a new secret in the provider's console, then paste it and its new expiry date into Settings → "
                + "Integrations. You get this because you manage the workspace."),
    CREDITS_LOW_SUBJECT("emails.creditsLow.subject", "Contact credits low",
            "{usedPercent} of this month's contact credits used", Limit.LINE),
    CREDITS_RUNNING_LOW_HEADING("emails.creditsLow.runningLowHeading", "Contact credits low",
            "Contact credits are running low", Limit.LINE),
    CREDITS_NEARLY_GONE_HEADING("emails.creditsLow.nearlyGoneHeading", "Contact credits low",
            "Contact credits are nearly gone", Limit.LINE),
    CREDITS_RUNNING_LOW_BODY("emails.creditsLow.runningLowBody", "Contact credits low",
            "Hi {firstName} — {workspaceName} has used {usedPercent} of this month's contact credits: "
                + "{creditsLeft} left until they reset on {resetsOn}."),
    CREDITS_NEARLY_GONE_BODY("emails.creditsLow.nearlyGoneBody", "Contact credits low",
            "Hi {firstName} — {workspaceName} has used {usedPercent} of this month's contact credits: "
                + "{creditsLeft} left until they reset on {resetsOn}. Once they are gone, Find email and Find "
                + "phone stop until then."),
    CREDITS_LOW_NOTE("emails.creditsLow.note", "Contact credits low",
            "You get this because you manage billing for the workspace."),
    CREDITS_USED_UP_SUBJECT("emails.creditsUsedUp.subject", "Contact credits used up",
            "Contact credits used up", Limit.LINE),
    CREDITS_USED_UP_HEADING("emails.creditsUsedUp.heading", "Contact credits used up",
            "Contact credits used up", Limit.LINE),
    CREDITS_USED_UP_BODY("emails.creditsUsedUp.body", "Contact credits used up",
            "Hi {firstName} — {workspaceName} has no contact credits left, so Find email and Find phone are paused "
                + "until the credits reset on {resetsOn}, or until more are added."),
    CREDITS_USED_UP_NOTE("emails.creditsUsedUp.note", "Contact credits used up",
            "You get this because you manage billing for the workspace."),
    PAYMENT_FAILED_SUBJECT("emails.paymentFailed.subject", "Payment failed",
            "Your Uncava payment failed", Limit.LINE),
    PAYMENT_FAILED_HEADING("emails.paymentFailed.heading", "Payment failed",
            "A payment failed", Limit.LINE),
    PAYMENT_FAILED_BODY("emails.paymentFailed.body", "Payment failed",
            "Hi {firstName} — the latest payment for {workspaceName}'s Uncava subscription did not go through. "
                + "Update the card from Settings → Billing and the invoice is retried."),
    PAYMENT_FAILED_GRACE_DAY("emails.paymentFailed.graceDay", "Payment failed",
            "If it is still unpaid after 1 day, no new month of contact credits is granted until it is."),
    PAYMENT_FAILED_GRACE_DAYS("emails.paymentFailed.graceDays", "Payment failed",
            "If it is still unpaid after {graceDays} days, no new month of contact credits is granted until it is."),
    PAYMENT_FAILED_NOTE("emails.paymentFailed.note", "Payment failed",
            "You get this because you manage billing for the workspace."),
    BOUGHT_CREDITS_EXPIRING_SUBJECT("emails.boughtCreditsExpiring.subject", "Bought credits expiring",
            "Bought contact credits expire on {expiresOn}", Limit.LINE),
    BOUGHT_CREDITS_EXPIRING_HEADING("emails.boughtCreditsExpiring.heading", "Bought credits expiring",
            "Bought credits expire soon", Limit.LINE),
    BOUGHT_CREDITS_EXPIRING_BODY("emails.boughtCreditsExpiring.body", "Bought credits expiring",
            "Hi {firstName} — {credits} of the contact credits {workspaceName} bought expire on {expiresOn}. "
                + "Bought credits are spent after the month's plan credits, so they lapse unless lookups run past "
                + "the plan's before then."),
    BOUGHT_CREDITS_EXPIRING_NOTE("emails.boughtCreditsExpiring.note", "Bought credits expiring",
            "You get this because you manage billing for the workspace."),
    TRIAL_ENDING_SUBJECT("emails.trialEnding.subject", "Trial ending",
            "Your Uncava trial ends on {endsOn}", Limit.LINE),
    TRIAL_ENDING_HEADING("emails.trialEnding.heading", "Trial ending",
            "Your trial ends soon", Limit.LINE),
    TRIAL_ENDING_BODY("emails.trialEnding.body", "Trial ending",
            "Hi {firstName} — {workspaceName}'s Uncava trial ends on {endsOn}. Choose a plan before then and your "
                + "team keeps finding contacts, searching and using AI without a break."),
    TRIAL_ENDING_NOTE("emails.trialEnding.note", "Trial ending",
            "You get this because you manage billing for the workspace."),
    TRIAL_ENDED_SUBJECT("emails.trialEnded.subject", "Trial ended",
            "Your Uncava trial has ended", Limit.LINE),
    TRIAL_ENDED_HEADING("emails.trialEnded.heading", "Trial ended",
            "Your trial has ended", Limit.LINE),
    TRIAL_ENDED_BODY("emails.trialEnded.body", "Trial ended",
            "Hi {firstName} — {workspaceName}'s Uncava trial has ended. Everything your team mapped is still "
                + "there; finding contacts, searching and AI resume once a plan is chosen."),
    TRIAL_ENDED_NOTE("emails.trialEnded.note", "Trial ended",
            "You get this because you manage billing for the workspace."),
    EXPORT_READY_SUBJECT("emails.exportReady.subject", "Workspace export ready",
            "Your Uncava export is ready", Limit.LINE),
    EXPORT_READY_HEADING("emails.exportReady.heading", "Workspace export ready",
            "Your export is ready", Limit.LINE),
    EXPORT_READY_BODY("emails.exportReady.body", "Workspace export ready",
            "Hi {firstName} — the export of everything in {workspaceName} is ready. Download it from Settings → "
                + "Data & retention before {expiresOn}, when it is deleted."),
    EXPORT_READY_NOTE("emails.exportReady.note", "Workspace export ready",
            "Only an admin can download it, and every download is recorded in the audit log."),
    WORKSPACE_PURGED_SUBJECT("emails.workspacePurged.subject", "Workspace deleted",
            "{workspaceName} has been permanently deleted", Limit.LINE),
    WORKSPACE_PURGED_HEADING("emails.workspacePurged.heading", "Workspace deleted",
            "Your workspace is deleted for good", Limit.LINE),
    WORKSPACE_PURGED_BODY("emails.workspacePurged.body", "Workspace deleted",
            "Everything {workspaceName} held in Uncava was permanently deleted on {purgedOn}: {records} and "
                + "{files}, including positions, candidates, notes, documents and recordings."),
    WORKSPACE_PURGED_CERTIFICATE("emails.workspacePurged.certificate", "Workspace deleted",
            "Deletion certificate {certificateId}, SHA-256 {sha256}. Uncava keeps the certificate, so this one can "
                + "be checked against it."),
    WORKSPACE_PURGED_NOTE("emails.workspacePurged.note", "Workspace deleted",
            "The audit trail and billing records are kept by id and name no one. Copies in Uncava's backups age "
                + "out on their usual schedule."),
    TASK_ASSIGNED_SUBJECT("emails.taskAssigned.subject", "Task assigned",
            "{actorName} assigned you: {taskTitle}", Limit.LINE),
    TASK_ASSIGNED_HEADING("emails.taskAssigned.heading", "Task assigned",
            "A task for you", Limit.LINE),
    TASK_ASSIGNED_BODY("emails.taskAssigned.body", "Task assigned",
            "Hi {firstName} — {actorName} assigned you {taskTitle} on {executiveName} for the {positionTitle} "
                + "search, due {due}."),
    TASK_ASSIGNED_NOTE("emails.taskAssigned.note", "Task assigned",
            "You get this because it was still unread in Uncava. Change what Uncava emails you in Settings → "
                + "Notifications."),
    MENTIONED_SUBJECT("emails.mentioned.subject", "Mentioned in a note",
            "{actorName} mentioned you in a note", Limit.LINE),
    MENTIONED_HEADING("emails.mentioned.heading", "Mentioned in a note",
            "You were mentioned", Limit.LINE),
    MENTIONED_BODY("emails.mentioned.body", "Mentioned in a note",
            "Hi {firstName} — {actorName} mentioned you in a note on {executiveName} for the {positionTitle} "
                + "search."),
    MENTIONED_NOTE("emails.mentioned.note", "Mentioned in a note",
            "Notes stay in Uncava, so this email doesn't carry it. Change what Uncava emails you in Settings → "
                + "Notifications."),
    DATA_COPY_REQUESTED_SUBJECT("emails.dataCopyRequested.subject", "Privacy request: a copy",
            "A candidate asked for a copy of their data", Limit.LINE),
    DATA_COPY_REQUESTED_HEADING("emails.dataCopyRequested.heading", "Privacy request: a copy",
            "A candidate asked for their data", Limit.LINE),
    DATA_COPY_REQUESTED_BODY("emails.dataCopyRequested.body", "Privacy request: a copy",
            "Hi {firstName} — {executiveName} asked, from their privacy page, for a copy of what your workspace "
                + "holds about them. Answer within one month."),
    DATA_COPY_REQUESTED_NOTE("emails.dataCopyRequested.note", "Privacy request: a copy",
            "Export everything held from the ⋯ menu on their record, then send it to them."),
    DELETION_REQUESTED_SUBJECT("emails.deletionRequested.subject", "Privacy request: deletion",
            "A candidate asked for their data to be deleted", Limit.LINE),
    DELETION_REQUESTED_HEADING("emails.deletionRequested.heading", "Privacy request: deletion",
            "A candidate asked to be deleted", Limit.LINE),
    DELETION_REQUESTED_BODY("emails.deletionRequested.body", "Privacy request: deletion",
            "Hi {firstName} — {executiveName} asked, from their privacy page, for what your workspace holds about "
                + "them to be deleted. Answer within one month."),
    DELETION_REQUESTED_NOTE("emails.deletionRequested.note", "Privacy request: deletion",
            "Delete them permanently from the ⋯ menu on their record, or tell them what you must keep and why."),
    OBJECTION_REQUESTED_SUBJECT("emails.objectionRequested.subject", "Privacy request: objection",
            "A candidate objected to being contacted", Limit.LINE),
    OBJECTION_REQUESTED_HEADING("emails.objectionRequested.heading", "Privacy request: objection",
            "A candidate objected", Limit.LINE),
    OBJECTION_REQUESTED_BODY("emails.objectionRequested.body", "Privacy request: objection",
            "Hi {firstName} — {executiveName} objected, from their privacy page, to your workspace holding and "
                + "using their details. They are marked do not contact and on your suppression list."),
    PRIVACY_REQUEST_DUE_SUBJECT("emails.privacyRequestDue.subject", "Privacy request due",
            "A privacy request is due soon", Limit.LINE),
    PRIVACY_REQUEST_DUE_HEADING("emails.privacyRequestDue.heading", "Privacy request due",
            "A privacy request is due soon", Limit.LINE),
    PRIVACY_REQUEST_DUE_BODY("emails.privacyRequestDue.body", "Privacy request due",
            "Hi {firstName} — {executiveName}'s privacy request is due on {dueOn}. Answer it, or mark it answered once "
                + "you have."),
    OBJECTION_RECORDED_SUBJECT("emails.objectionRecorded.subject", "Objection recorded",
            "A candidate asked not to be contacted", Limit.LINE),
    OBJECTION_RECORDED_HEADING("emails.objectionRecorded.heading", "Objection recorded",
            "A candidate asked not to be contacted", Limit.LINE),
    OBJECTION_RECORDED_BODY("emails.objectionRecorded.body", "Objection recorded",
            "Hi {firstName} — {colleagueName} recorded that {executiveName} asked not to be contacted. They are "
                + "marked do not contact and on your suppression list, and every email to them has stopped."),
    OBJECTION_RECORDED_NOTE("emails.objectionRecorded.note", "Objection recorded",
            "Only an admin can lift it, from the suppression list in Settings."),
    DAILY_DIGEST_SUBJECT("emails.dailyDigest.subject", "Daily digest",
            "Your Uncava day — {date}", Limit.LINE),
    DAILY_DIGEST_WORKSPACE_SUBJECT("emails.dailyDigest.workspaceSubject", "Daily digest",
            "Your Uncava day — {date} · {workspaceName}", Limit.LINE),
    DAILY_DIGEST_GONE_QUIET_BODY("emails.dailyDigest.goneQuietBody", "Daily digest",
            "Still relevant? Close it or give it a new date in Uncava and it leaves this email."),
    DAILY_DIGEST_NOTE("emails.dailyDigest.note", "Daily digest",
            "A digest goes each working-day morning there is something on your list. Change it or turn it off in "
                + "Settings → Notifications.");

    public static final String PAGE = "Emails";

    private final String key;
    private final String area;
    private final String shippedText;
    private final @Nullable Integer maxLength;

    EmailWording(String key, String area, String shippedText) {
        this(key, area, shippedText, null);
    }

    EmailWording(String key, String area, String shippedText, @Nullable Integer maxLength) {
        this.key = key;
        this.area = area;
        this.shippedText = shippedText;
        this.maxLength = maxLength;
    }

    public String key() {
        return key;
    }

    public String area() {
        return area;
    }

    /** Null for a paragraph or a note, which take the email kind's limit. */
    public @Nullable Integer maxLength() {
        return maxLength;
    }

    public String shippedText() {
        return shippedText;
    }

    /** A subject or a heading is one line, kept short. */
    private static final class Limit {

        private static final int LINE = 150;
    }
}
