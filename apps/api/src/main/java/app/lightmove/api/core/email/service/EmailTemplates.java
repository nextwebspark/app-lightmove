package app.lightmove.api.core.email.service;

import static app.lightmove.api.core.email.render.EmailPhrase.plain;
import static app.lightmove.api.core.email.render.EmailPhrase.strong;

import static app.lightmove.api.core.email.constant.EmailWording.*;

import app.lightmove.api.core.email.constant.AiDisclosure;
import app.lightmove.api.core.config.LightMoveProperties;
import app.lightmove.api.core.email.constant.EmailWording;
import app.lightmove.api.core.email.constant.PrivacyRequestEmailKind;
import app.lightmove.api.core.email.model.EmailMessage;
import app.lightmove.api.core.email.model.UnsubscribeLink;
import app.lightmove.api.core.email.render.EmailAction;
import app.lightmove.api.core.email.render.EmailBlock;
import app.lightmove.api.core.email.render.EmailChoices;
import app.lightmove.api.core.email.render.EmailContent;
import app.lightmove.api.core.email.render.EmailNote;
import app.lightmove.api.core.email.render.EmailParagraph;
import app.lightmove.api.core.email.render.EmailPhrase;
import app.lightmove.api.core.email.render.EmailRenderer;
import app.lightmove.api.core.email.render.IndefiniteArticle;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

/**
 * What each transactional email says; how it looks is {@link EmailRenderer}'s. User-typed values travel
 * as {@code EmailPhrase}, which escapes them for the HTML half.
 */
@Component
public class EmailTemplates {

    private final EmailRenderer renderer;
    private final Duration invitationTtl;
    private final EmailWords words;

    public EmailTemplates(LightMoveProperties properties, EmailWords words) {
        this.renderer = new EmailRenderer(properties.web().baseUrl(), properties.legal().candidateNoticeUrl());
        this.invitationTtl = properties.auth().invitationTtl();
        this.words = words;
    }

    public EmailMessage buildVerificationEmail(String recipient, String recipientName, String verifyLink) {
        return renderer.render(recipient, words.text(VERIFICATION_SUBJECT), EmailContent.of(
                words.text(VERIFICATION_HEADING),
                words.paragraph(VERIFICATION_BODY, Map.of("firstName", plain(firstName(recipientName)))),
                new EmailAction("Confirm email", verifyLink),
                words.note(VERIFICATION_NOTE)));
    }

    public EmailMessage buildPasswordResetEmail(String recipient, String recipientName, String resetLink) {
        return renderer.render(recipient, words.text(PASSWORD_RESET_SUBJECT), EmailContent.of(
                words.text(PASSWORD_RESET_HEADING),
                words.paragraph(PASSWORD_RESET_BODY, Map.of("firstName", plain(firstName(recipientName)))),
                new EmailAction("Reset password", resetLink),
                words.note(PASSWORD_RESET_NOTE)));
    }

    /** The only place a lockout is explained: login deliberately will not. No link, no token. */
    public EmailMessage buildAccountLockedEmail(String recipient, String recipientName, String lockedUntil) {
        return renderer.render(recipient, words.text(ACCOUNT_LOCKED_SUBJECT), EmailContent.of(
                words.text(ACCOUNT_LOCKED_HEADING),
                words.paragraph(ACCOUNT_LOCKED_BODY, Map.of(
                        "firstName", plain(firstName(recipientName)), "lockedUntil", strong(lockedUntil))),
                words.note(ACCOUNT_LOCKED_NOTE)));
    }

    /** To the mailbox, the one channel an attacker who changed the password does not control. */
    public EmailMessage buildPasswordChangedEmail(String recipient, String recipientName, String resetLink) {
        return renderer.render(recipient, words.text(PASSWORD_CHANGED_SUBJECT), EmailContent.of(
                words.text(PASSWORD_CHANGED_HEADING),
                words.paragraph(PASSWORD_CHANGED_BODY, Map.of("firstName", plain(firstName(recipientName)))),
                new EmailAction("Reset your password", resetLink),
                words.note(PASSWORD_CHANGED_NOTE)));
    }

    /**
     * The last email the address gets from Uncava as this account: sent as the account is deleted, to the address it
     * had, since the row keeps none afterwards. No link — there is nothing left to sign in to.
     */
    public EmailMessage buildAccountDeletedEmail(String recipient, String recipientName) {
        return renderer.render(recipient, words.text(ACCOUNT_DELETED_SUBJECT), EmailContent.of(
                words.text(ACCOUNT_DELETED_HEADING),
                words.paragraph(ACCOUNT_DELETED_BODY, Map.of("firstName", plain(firstName(recipientName)))),
                words.note(ACCOUNT_DELETED_NOTE)));
    }

    /** To the mailbox, as a password change is: a stolen session that turned it on would lock the owner out. */
    public EmailMessage buildTwoFactorEnabledEmail(String recipient, String recipientName, String securityLink) {
        return renderer.render(recipient, words.text(TWO_FACTOR_ON_SUBJECT), EmailContent.of(
                words.text(TWO_FACTOR_ON_HEADING),
                words.paragraph(TWO_FACTOR_ON_BODY, Map.of("firstName", plain(firstName(recipientName)))),
                new EmailAction("Review your security settings", securityLink),
                words.note(TWO_FACTOR_ON_NOTE)));
    }

    public EmailMessage buildTwoFactorDisabledEmail(String recipient, String recipientName, String resetLink) {
        return renderer.render(recipient, words.text(TWO_FACTOR_OFF_SUBJECT), EmailContent.of(
                words.text(TWO_FACTOR_OFF_HEADING),
                words.paragraph(TWO_FACTOR_OFF_BODY, Map.of("firstName", plain(firstName(recipientName)))),
                new EmailAction("Reset your password", resetLink),
                words.note(TWO_FACTOR_OFF_NOTE)));
    }

    public EmailMessage buildInvitationEmail(String recipient, String inviterName, String workspaceName,
                                             String role, String acceptLink) {
        Map<String, String> who = Map.of("inviterName", inviterName, "workspaceName", workspaceName);
        String roleName = role.toLowerCase();
        return renderer.render(recipient, words.text(INVITATION_SUBJECT, who),
                EmailContent.of(
                        words.text(INVITATION_HEADING, who),
                        words.paragraph(startsWithVowel(roleName) ? INVITATION_BODY_AN : INVITATION_BODY_A, Map.of(
                                "workspaceName", strong(workspaceName), "role", plain(roleName))),
                        new EmailAction("Accept invitation", acceptLink),
                        words.note(INVITATION_NOTE, Map.of("lifetime", plain(invitationLifetime())))));
    }

    /** Framed around the client they represent: a read-only guest, not staff. */
    public EmailMessage buildClientInvitationEmail(String recipient, String inviterName, String workspaceName,
                                                   String clientName, String acceptLink) {
        Map<String, String> who = Map.of("inviterName", inviterName, "clientName", clientName);
        return renderer.render(recipient, words.text(CLIENT_INVITATION_SUBJECT, who),
                EmailContent.of(
                        words.text(CLIENT_INVITATION_HEADING, who),
                        words.paragraph(CLIENT_INVITATION_BODY, Map.of(
                                "workspaceName", plain(workspaceName), "clientName", strong(clientName))),
                        new EmailAction("Open your portal", acceptLink),
                        words.note(CLIENT_INVITATION_NOTE, Map.of("lifetime", plain(invitationLifetime())))));
    }

    /** A notice to an existing member; an external contact gets {@link #buildInvitationEmail} instead. */
    public EmailMessage buildRepresentativeAddedEmail(String recipient, String recipientName,
                                                      String adderName, String workspaceName,
                                                      String clientName) {
        Map<String, String> client = Map.of("clientName", clientName);
        return renderer.render(recipient, words.text(REPRESENTATIVE_ADDED_SUBJECT, client),
                EmailContent.of(
                        words.text(REPRESENTATIVE_ADDED_HEADING, client),
                        words.paragraph(REPRESENTATIVE_ADDED_BODY, Map.of(
                                "firstName", plain(firstName(recipientName)), "adderName", plain(adderName),
                                "clientName", strong(clientName), "workspaceName", plain(workspaceName)))));
    }

    /** Active representatives only: accepting an invitation already seats an INVITED one on every parked mandate. */
    public EmailMessage buildAttachedToMandateEmail(String recipient, String recipientName,
                                                    String adderName, String clientName,
                                                    String positionTitle) {
        return renderer.render(recipient,
                words.text(SEARCH_SHARED_SUBJECT, Map.of("positionTitle", positionTitle)),
                EmailContent.of(
                        words.text(SEARCH_SHARED_HEADING),
                        words.paragraph(SEARCH_SHARED_BODY, Map.of(
                                "firstName", plain(firstName(recipientName)), "adderName", plain(adderName),
                                "positionTitle", strong(positionTitle), "clientName", strong(clientName)))));
    }

    public EmailMessage buildAddedToProjectEmail(String recipient, String recipientName, String adderName,
                                                 String positionTitle, String clientName, String role,
                                                 String projectLink) {
        String roleName = role.toLowerCase();
        return renderer.render(recipient,
                words.text(ADDED_TO_SEARCH_SUBJECT, Map.of("positionTitle", positionTitle)),
                EmailContent.of(
                        words.text(ADDED_TO_SEARCH_HEADING),
                        words.paragraph(startsWithVowel(roleName) ? ADDED_TO_SEARCH_BODY_AN : ADDED_TO_SEARCH_BODY_A,
                                Map.of("firstName", plain(firstName(recipientName)), "adderName", plain(adderName),
                                        "positionTitle", strong(positionTitle), "clientName", strong(clientName),
                                        "role", plain(roleName))),
                        new EmailAction("Open the search", projectLink),
                        words.note(ADDED_TO_SEARCH_NOTE)));
    }

    public EmailMessage buildProjectRoleChangedEmail(String recipient, String recipientName, String actorName,
                                                     String positionTitle, String clientName, String role,
                                                     String projectLink) {
        String roleName = role.toLowerCase();
        return renderer.render(recipient,
                words.text(SEARCH_ROLE_CHANGED_SUBJECT, Map.of("positionTitle", positionTitle)),
                EmailContent.of(
                        words.text(SEARCH_ROLE_CHANGED_HEADING),
                        words.paragraph(
                                startsWithVowel(roleName) ? SEARCH_ROLE_CHANGED_BODY_AN : SEARCH_ROLE_CHANGED_BODY_A,
                                Map.of("firstName", plain(firstName(recipientName)), "actorName", plain(actorName),
                                        "positionTitle", strong(positionTitle), "clientName", strong(clientName),
                                        "role", strong(roleName))),
                        new EmailAction("Open the search", projectLink)));
    }

    /** To a workspace's admins, ahead of its own OAuth app's client secret lapsing and on the day it does. */
    public EmailMessage buildIntegrationSecretExpiryEmail(String recipient, String recipientName, String workspaceName,
                                                          String providerName, String expiresOn, long daysLeft,
                                                          String settingsLink) {
        boolean expired = daysLeft < 0;
        boolean today = daysLeft == 0;
        Map<String, String> secret = Map.of("providerName", providerName, "expiresOn", expiresOn);
        Map<String, EmailPhrase> lead = Map.of("firstName", plain(firstName(recipientName)),
                "workspaceName", strong(workspaceName), "providerName", plain(providerName),
                "expiresOn", strong(expiresOn), "daysLeft", plain(String.valueOf(daysLeft)));
        EmailWording body = expired ? SECRET_EXPIRED_BODY
                : today ? SECRET_EXPIRES_TODAY_BODY
                : daysLeft == 1 ? SECRET_EXPIRES_IN_A_DAY_BODY : SECRET_EXPIRES_IN_DAYS_BODY;
        return renderer.render(recipient,
                words.text(expired ? SECRET_EXPIRED_SUBJECT : today ? SECRET_EXPIRES_TODAY_SUBJECT
                        : SECRET_EXPIRES_SOON_SUBJECT, secret),
                EmailContent.of(
                        words.text(expired ? SECRET_EXPIRED_HEADING : today ? SECRET_EXPIRES_TODAY_HEADING
                                : SECRET_EXPIRES_SOON_HEADING),
                        words.paragraph(body, lead),
                        new EmailAction("Open Integrations", settingsLink),
                        words.note(SECRET_EXPIRY_NOTE)));
    }

    /**
     * To each admin of every workspace, at least 30 days before a new sub-processor handles its data (#1491): the
     * contract's notice. The one link opens the objection in Settings; the published list is named in the note.
     */
    public EmailMessage buildSubprocessorNoticeEmail(String recipient, String recipientName, String workspaceName,
                                                     String provider, String receives, String purpose, String region,
                                                     String effectiveOn, String listLink, String objectLink) {
        return renderer.render(recipient, "A new Uncava sub-processor from %s: %s".formatted(effectiveOn, provider),
                EmailContent.of(
                        "A new sub-processor",
                        EmailParagraph.of("Hi %s — from %s, Uncava will use %s as a sub-processor of %s's data.",
                                plain(firstName(recipientName)), strong(effectiveOn), strong(provider),
                                strong(workspaceName)),
                        EmailParagraph.of("What it receives: %s. Purpose: %s. Region: %s.",
                                plain(receives), plain(purpose), plain(region)),
                        EmailParagraph.of("If your workspace objects, tell us before it takes effect, in %s.",
                                strong("Settings → Data & retention")),
                        new EmailAction("Object to this change", objectLink),
                        EmailNote.of("The published list of sub-processors is at %s. You get this because you "
                                + "manage the workspace.", plain(listLink))));
    }

    /** To a workspace's billing managers, once per billing month at 80% and again at 90% of its plan's credits. */
    public EmailMessage buildContactCreditsLowEmail(String recipient, String recipientName, String workspaceName,
                                                    int usedPercent, long creditsLeft, String resetsOn,
                                                    EmailAction moreCredits) {
        boolean urgent = usedPercent >= 90;
        return renderer.render(recipient,
                words.text(CREDITS_LOW_SUBJECT, Map.of("usedPercent", usedPercent + "%")), EmailContent.of(
                        words.text(urgent ? CREDITS_NEARLY_GONE_HEADING : CREDITS_RUNNING_LOW_HEADING),
                        words.paragraph(urgent ? CREDITS_NEARLY_GONE_BODY : CREDITS_RUNNING_LOW_BODY, Map.of(
                                "firstName", plain(firstName(recipientName)), "workspaceName", strong(workspaceName),
                                "usedPercent", strong(usedPercent + "%"),
                                "creditsLeft", strong(creditsLeftOf(creditsLeft)), "resetsOn", strong(resetsOn))),
                        moreCredits,
                        words.note(CREDITS_LOW_NOTE)));
    }

    public EmailMessage buildContactCreditsUsedUpEmail(String recipient, String recipientName, String workspaceName,
                                                       String resetsOn, EmailAction moreCredits) {
        return renderer.render(recipient, words.text(CREDITS_USED_UP_SUBJECT), EmailContent.of(
                words.text(CREDITS_USED_UP_HEADING),
                words.paragraph(CREDITS_USED_UP_BODY, Map.of("firstName", plain(firstName(recipientName)),
                        "workspaceName", strong(workspaceName), "resetsOn", strong(resetsOn))),
                moreCredits,
                words.note(CREDITS_USED_UP_NOTE)));
    }

    /** Once per failed invoice: Stripe retries the card on its own, and each attempt is another event. */
    public EmailMessage buildPaymentFailedEmail(String recipient, String recipientName, String workspaceName,
                                                long graceDays, String billingLink) {
        return renderer.render(recipient, words.text(PAYMENT_FAILED_SUBJECT), EmailContent.of(
                words.text(PAYMENT_FAILED_HEADING),
                words.paragraph(PAYMENT_FAILED_BODY, Map.of(
                        "firstName", plain(firstName(recipientName)), "workspaceName", strong(workspaceName))),
                words.paragraph(graceDays == 1 ? PAYMENT_FAILED_GRACE_DAY : PAYMENT_FAILED_GRACE_DAYS,
                        Map.of("graceDays", plain(String.valueOf(graceDays)))),
                new EmailAction("Open billing", billingLink),
                words.note(PAYMENT_FAILED_NOTE)));
    }

    /** Once per pack bought, a week before what is left of it lapses. */
    public EmailMessage buildPurchasedCreditsExpiringEmail(String recipient, String recipientName,
                                                           String workspaceName, long credits, String expiresOn,
                                                           String billingLink) {
        return renderer.render(recipient,
                words.text(BOUGHT_CREDITS_EXPIRING_SUBJECT, Map.of("expiresOn", expiresOn)),
                EmailContent.of(
                        words.text(BOUGHT_CREDITS_EXPIRING_HEADING),
                        words.paragraph(BOUGHT_CREDITS_EXPIRING_BODY, Map.of(
                                "firstName", plain(firstName(recipientName)), "credits", strong(creditsLeftOf(credits)),
                                "workspaceName", strong(workspaceName), "expiresOn", strong(expiresOn))),
                        new EmailAction("Open billing", billingLink),
                        words.note(BOUGHT_CREDITS_EXPIRING_NOTE)));
    }

    /** Once per trial, a few days before it ends. */
    public EmailMessage buildTrialEndingEmail(String recipient, String recipientName, String workspaceName,
                                              String endsOn, String billingLink) {
        return renderer.render(recipient, words.text(TRIAL_ENDING_SUBJECT, Map.of("endsOn", endsOn)),
                EmailContent.of(
                        words.text(TRIAL_ENDING_HEADING),
                        words.paragraph(TRIAL_ENDING_BODY, Map.of("firstName", plain(firstName(recipientName)),
                                "workspaceName", strong(workspaceName), "endsOn", strong(endsOn))),
                        new EmailAction("Choose a plan", billingLink),
                        words.note(TRIAL_ENDING_NOTE)));
    }

    /** Once per trial, the day it ends unpaid. */
    public EmailMessage buildTrialEndedEmail(String recipient, String recipientName, String workspaceName,
                                             String billingLink) {
        return renderer.render(recipient, words.text(TRIAL_ENDED_SUBJECT), EmailContent.of(
                words.text(TRIAL_ENDED_HEADING),
                words.paragraph(TRIAL_ENDED_BODY, Map.of(
                        "firstName", plain(firstName(recipientName)), "workspaceName", strong(workspaceName))),
                new EmailAction("Choose a plan", billingLink),
                words.note(TRIAL_ENDED_NOTE)));
    }

    /** To whoever started a whole-workspace export, once its zip is built. */
    public EmailMessage buildWorkspaceExportReadyEmail(String recipient, String recipientName, String workspaceName,
                                                       String expiresOn, String dataLink) {
        return renderer.render(recipient, words.text(EXPORT_READY_SUBJECT), EmailContent.of(
                words.text(EXPORT_READY_HEADING),
                words.paragraph(EXPORT_READY_BODY, Map.of("firstName", plain(firstName(recipientName)),
                        "workspaceName", strong(workspaceName), "expiresOn", strong(expiresOn))),
                new EmailAction("Open Data & retention", dataLink),
                words.note(EXPORT_READY_NOTE)));
    }

    /**
     * To whoever deleted the workspace, once its grace period is over and everything is gone. Nobody can sign in to it
     * by then, so the certificate's id and hash travel here rather than behind a link.
     */
    public EmailMessage buildWorkspacePurgedEmail(String recipient, String workspaceName, String purgedOn,
                                                  String certificateId, long rows, long files, String sha256) {
        return renderer.render(recipient, words.text(WORKSPACE_PURGED_SUBJECT, Map.of("workspaceName", workspaceName)),
                EmailContent.of(
                        words.text(WORKSPACE_PURGED_HEADING),
                        words.paragraph(WORKSPACE_PURGED_BODY, Map.of(
                                "workspaceName", strong(workspaceName), "purgedOn", strong(purgedOn),
                                "records", plain(String.format(Locale.ENGLISH,
                                        rows == 1 ? "%,d record" : "%,d records", rows)),
                                "files", plain(String.format(Locale.ENGLISH,
                                        files == 1 ? "%,d file" : "%,d files", files)))),
                        words.paragraph(WORKSPACE_PURGED_CERTIFICATE, Map.of(
                                "certificateId", plain(certificateId), "sha256", plain(sha256))),
                        words.note(WORKSPACE_PURGED_NOTE)));
    }

    /** A task someone else put on the recipient, still unread in the bell after the email delay. */
    public EmailMessage buildTaskAssignedEmail(String recipient, String recipientName, String actorName,
                                               String taskTitle, String executiveName, String positionTitle,
                                               String due, String link) {
        return renderer.render(recipient,
                words.text(TASK_ASSIGNED_SUBJECT, Map.of("actorName", actorName, "taskTitle", taskTitle)),
                EmailContent.of(
                        words.text(TASK_ASSIGNED_HEADING),
                        words.paragraph(TASK_ASSIGNED_BODY, Map.of("firstName", plain(firstName(recipientName)),
                                "actorName", plain(actorName), "taskTitle", strong(taskTitle),
                                "executiveName", strong(executiveName), "positionTitle", plain(positionTitle),
                                "due", strong(due))),
                        new EmailAction("Open the task", link),
                        words.note(TASK_ASSIGNED_NOTE)));
    }

    /** A mention in a note, still unread after the email delay. Names the note and never quotes it. */
    public EmailMessage buildMentionedEmail(String recipient, String recipientName, String actorName,
                                            String executiveName, String positionTitle, String link) {
        return renderer.render(recipient, words.text(MENTIONED_SUBJECT, Map.of("actorName", actorName)),
                EmailContent.of(
                        words.text(MENTIONED_HEADING),
                        words.paragraph(MENTIONED_BODY, Map.of("firstName", plain(firstName(recipientName)),
                                "actorName", plain(actorName), "executiveName", strong(executiveName),
                                "positionTitle", plain(positionTitle))),
                        new EmailAction("Read the note", link),
                        words.note(MENTIONED_NOTE)));
    }

    /**
     * A privacy notice (#923, GDPR Art. 14), sent by Uncava in the firm's name: the firm is the controller, so it heads
     * the email and receives the replies. It names where the details came from and the basis, never the details.
     */
    public EmailMessage buildPrivacyNoticeEmail(String recipient, String firm, String replyTo, String sourcePhrase,
                                                String basisPhrase, String pageLink, String noticeUrl,
                                                UnsubscribeLink stop) {
        return renderer.renderPrivacyMail(recipient, "How %s holds your details".formatted(firm), EmailContent.of(
                "How we hold your details",
                EmailParagraph.of("%s holds some of your professional details, such as your name, career history and "
                                + "work contact details, which came from %s. We hold them to consider you for senior "
                                + "roles, on the basis of %s.",
                        strong(firm), plain(sourcePhrase), plain(basisPhrase)),
                EmailParagraph.of("You can object, ask for a copy of what we hold, or ask us to delete it at any time."),
                aiDisclosure(),
                new EmailAction("See what we hold and your choices", pageLink),
                EmailNote.of("Our full privacy notice is at %s. Questions go to %s, or reply to this email.",
                        plain(noticeUrl), plain(replyTo))), firm, replyTo, stop);
    }

    /**
     * A consent request (V280) in the firm's name: who holds what and from where, what each yes covers, then every
     * answer as an equal button, broadest first and none pre-selected. A button opens the person's page with that answer
     * shown; only the page's Confirm records it, since a mail scanner opens every link. {@code roleTitle} names the
     * position asked about, null when only future roles are.
     */
    public EmailMessage buildConsentRequestEmail(String recipient, String recipientName, String firm, String replyTo,
                                                 String sourcePhrase, String roleTitle, List<String> covers,
                                                 List<EmailAction> answers, String noticeUrl, String linkUntil,
                                                 UnsubscribeLink stop) {
        List<EmailBlock> blocks = new ArrayList<>();
        blocks.add(greetingOf(recipientName));
        blocks.add(EmailParagraph.of("%s holds some of your professional details, which came from %s.",
                plain(firm), plain(sourcePhrase)));
        blocks.add(roleTitle == null
                ? EmailParagraph.of("We'd like to keep you in mind for future roles, if you agree.")
                : EmailParagraph.of("We're searching for %s and think your experience fits. We'd like to know whether "
                        + "we may consider you.", plain(IndefiniteArticle.before(roleTitle))));
        blocks.add(EmailParagraph.of("What a yes means:"));
        covers.forEach(cover -> blocks.add(EmailParagraph.of("• %s", plain(cover))));
        blocks.add(EmailParagraph.of("It's your choice, and a no is as easy as a yes: if you say no, we won't contact "
                + "you again. You can change your mind at any time. If you don't answer, nothing changes."));
        blocks.add(aiDisclosure());
        blocks.add(new EmailChoices(answers));
        blocks.add(consentCloseOf("This link works until %s.".formatted(linkUntil), noticeUrl, replyTo));
        String subject = roleTitle == null ? "%s would like your permission".formatted(firm)
                : "May we consider you for %s role?".formatted(IndefiniteArticle.before(roleTitle));
        return renderer.renderPrivacyMail(recipient, subject, new EmailContent("Your permission", blocks), firm,
                replyTo, stop);
    }

    /**
     * An older consent request per purpose (#1267), kept for one release while a client may still send purposes: who
     * holds what and from where, then each purpose it asks about, answered on the page.
     */
    public EmailMessage buildPurposeConsentRequestEmail(String recipient, String recipientName, String firm,
                                                        String replyTo, String sourcePhrase, List<String> asking,
                                                        String pageLink, String noticeUrl, String linkUntil,
                                                        UnsubscribeLink stop) {
        List<EmailBlock> blocks = new ArrayList<>();
        blocks.add(greetingOf(recipientName));
        blocks.add(EmailParagraph.of("%s holds some of your professional details, which came from %s.",
                plain(firm), plain(sourcePhrase)));
        blocks.add(EmailParagraph.of("We'd like your permission to:"));
        asking.forEach(ask -> blocks.add(EmailParagraph.of("• %s", plain(ask))));
        blocks.add(EmailParagraph.of("Each is a separate choice, and you can say no to any of them. If you don't "
                + "answer, nothing changes."));
        blocks.add(aiDisclosure());
        blocks.add(new EmailAction("Choose your answers", pageLink));
        blocks.add(consentCloseOf("This link works until %s.".formatted(linkUntil), noticeUrl, replyTo));
        return renderer.renderPrivacyMail(recipient, "%s would like your permission".formatted(firm),
                new EmailContent("Your permission", blocks), firm, replyTo, stop);
    }

    /**
     * Phase 3: whether the firm may share the person's profile with its client for one role. A confidential search, or
     * a firm that chose not to, says "a confidential client"; it never claims nothing has been shared.
     */
    public EmailMessage buildShareConsentRequestEmail(String recipient, String recipientName, String firm,
                                                      String replyTo, String sourcePhrase, String roleTitle,
                                                      String clientName, String pageLink, String noticeUrl,
                                                      String linkUntil, UnsubscribeLink stop) {
        String searchFor = clientName == null ? "a confidential client" : clientName;
        String shareWith = clientName == null ? "the client" : clientName;
        return renderer.renderPrivacyMail(recipient,
                "May we share your profile for %s role?".formatted(IndefiniteArticle.before(roleTitle)),
                new EmailContent("Your permission", List.of(
                        greetingOf(recipientName),
                        EmailParagraph.of("%s is searching for %s for %s. We hold some of your professional "
                                + "details, which came from %s.", plain(firm),
                                plain(IndefiniteArticle.before(roleTitle)), plain(searchFor),
                                plain(sourcePhrase)),
                        EmailParagraph.of("We think your experience fits, and we'd like your permission to share your "
                                + "profile with %s. It's your choice. If you don't answer, nothing changes.",
                                plain(shareWith)),
                        aiDisclosure(),
                        new EmailAction("Choose your answer", pageLink),
                        consentCloseOf("This link works until %s.".formatted(linkUntil), noticeUrl, replyTo))),
                firm, replyTo, stop);
    }

    /**
     * A renewal in the firm's filled words (#1477), each paragraph escaped, inside a frame that is never theirs: its two
     * answers (V280) are equal buttons, each opening the page with that answer shown.
     */
    public EmailMessage buildConsentRenewalEmail(String recipient, String firm, String replyTo, String subject,
                                                 String body, List<EmailAction> answers, String noticeUrl,
                                                 String linkUntil, UnsubscribeLink stop) {
        List<EmailBlock> blocks = new ArrayList<>();
        for (String paragraph : body.strip().split("\\R\\s*\\R")) {
            if (!paragraph.isBlank()) {
                blocks.add(EmailParagraph.of("%s", plain(paragraph.strip().replaceAll("\\s*\\R\\s*", " "))));
            }
        }
        blocks.add(aiDisclosure());
        blocks.add(new EmailChoices(answers));
        blocks.add(consentCloseOf("This link works until %s.".formatted(linkUntil), noticeUrl, replyTo));
        return renderer.renderPrivacyMail(recipient, subject, new EmailContent("Your permission", blocks), firm, replyTo,
                stop);
    }

    /**
     * What the person just answered, and the link to change their mind while anything they agreed to is in force.
     * {@code manageLink} is null once nothing is.
     */
    public EmailMessage buildConsentConfirmationEmail(String recipient, String recipientName, String firm,
                                                      String replyTo, String recordedOn, List<String> answerLines,
                                                      String manageLink, String manageUntil, String noticeUrl,
                                                      UnsubscribeLink stop) {
        List<EmailBlock> blocks = new ArrayList<>();
        blocks.add(greetingOf(recipientName));
        blocks.add(EmailParagraph.of("Thank you. On %s %s recorded your answers:", plain(recordedOn), plain(firm)));
        answerLines.forEach(line -> blocks.add(EmailParagraph.of("• %s", plain(line))));
        blocks.add(EmailParagraph.of("You can change your mind at any time, and withdrawing is as easy as agreeing."));
        blocks.add(aiDisclosure());
        if (manageLink != null) {
            blocks.add(new EmailAction("Manage your consents", manageLink));
            blocks.add(consentCloseOf("This link works until %s. Keep this email so you can use it."
                    .formatted(manageUntil), noticeUrl, replyTo));
        } else {
            blocks.add(consentCloseOf("", noticeUrl, replyTo));
        }
        return renderer.renderPrivacyMail(recipient, "Your answers to %s".formatted(firm),
                new EmailContent("Your answers are saved", blocks), firm, replyTo, stop);
    }

    private static EmailParagraph greetingOf(String recipientName) {
        return EmailParagraph.of("Dear %s,", plain(firstName(recipientName)));
    }

    /** C4 (#1481): a paragraph of its own in every privacy email, never the firm's to edit. */
    private static EmailParagraph aiDisclosure() {
        return EmailParagraph.of("%s", plain(AiDisclosure.SENTENCE));
    }

    private static EmailNote consentCloseOf(String validity, String noticeUrl, String replyTo) {
        return EmailNote.of((validity.isEmpty() ? "" : validity + " ") + "Our privacy notice at %s explains how we use "
                + "your details. Questions go to %s, or reply to this email.", plain(noticeUrl), plain(replyTo));
    }

    /**
     * The privacy footer an outreach email ends with; added at send, so a consultant's body never holds it. Uncava's
     * own notice to the executive is linked once it is published ({@code candidateNoticeUrl}, #1490).
     */
    public String buildOutreachPrivacyFooterHtml(String statement, String noticeUrl, String stopEmailsUrl,
                                                 String candidateNoticeUrl) {
        String uncavaNotice = candidateNoticeUrl == null ? ""
                : "<a href=\"" + escaped(candidateNoticeUrl) + "\" style=\"color:#2563eb\">"
                        + EmailRenderer.CANDIDATE_NOTICE_LABEL + "</a> &middot; ";
        return "<p style=\"margin:16px 0 0;padding-top:10px;border-top:1px solid #e5e7eb;font-size:12px;"
                + "line-height:1.55;color:#6b7280\">" + escaped(statement)
                + " <a href=\"" + escaped(noticeUrl) + "\" style=\"color:#2563eb\">Our privacy notice</a> &middot; "
                + uncavaNotice
                + "<a href=\"" + escaped(stopEmailsUrl) + "\" style=\"color:#2563eb\">" + EmailRenderer.STOP_EMAILS_LABEL
                + "</a></p>";
    }

    /** To each admin, when a person asks from their privacy page; the request itself is answered by a person. */
    public EmailMessage buildPrivacyRequestEmail(String recipient, String recipientName, String executiveName,
                                                 PrivacyRequestEmailKind kind, String link) {
        Map<String, EmailPhrase> who = Map.of(
                "firstName", plain(firstName(recipientName)), "executiveName", strong(executiveName));
        return switch (kind) {
            case COPY -> renderer.render(recipient, words.text(DATA_COPY_REQUESTED_SUBJECT), EmailContent.of(
                    words.text(DATA_COPY_REQUESTED_HEADING),
                    words.paragraph(DATA_COPY_REQUESTED_BODY, who),
                    new EmailAction("Open their record", link),
                    words.note(DATA_COPY_REQUESTED_NOTE)));
            case DELETION -> renderer.render(recipient, words.text(DELETION_REQUESTED_SUBJECT), EmailContent.of(
                    words.text(DELETION_REQUESTED_HEADING),
                    words.paragraph(DELETION_REQUESTED_BODY, who),
                    new EmailAction("Open their record", link),
                    words.note(DELETION_REQUESTED_NOTE)));
            case OBJECTION -> renderer.render(recipient, words.text(OBJECTION_REQUESTED_SUBJECT), EmailContent.of(
                    words.text(OBJECTION_REQUESTED_HEADING),
                    words.paragraph(OBJECTION_REQUESTED_BODY, who),
                    new EmailAction("Open their record", link)));
        };
    }

    /** To every admin, a week before a privacy request is due. */
    public EmailMessage buildPrivacyRequestDueEmail(String recipient, String recipientName, String executiveName,
                                                    String dueOn, String link) {
        return renderer.render(recipient, words.text(PRIVACY_REQUEST_DUE_SUBJECT), EmailContent.of(
                words.text(PRIVACY_REQUEST_DUE_HEADING),
                words.paragraph(PRIVACY_REQUEST_DUE_BODY, Map.of("firstName", plain(firstName(recipientName)),
                        "executiveName", strong(executiveName), "dueOn", plain(dueOn))),
                new EmailAction("Open privacy requests", link)));
    }

    /** To each other admin, when a colleague records that a person asked not to be contacted (B16). */
    public EmailMessage buildObjectionRecordedEmail(String recipient, String recipientName, String colleagueName,
                                                    String executiveName, String link) {
        return renderer.render(recipient, words.text(OBJECTION_RECORDED_SUBJECT), EmailContent.of(
                words.text(OBJECTION_RECORDED_HEADING),
                words.paragraph(OBJECTION_RECORDED_BODY, Map.of("firstName", plain(firstName(recipientName)),
                        "colleagueName", plain(colleagueName), "executiveName", strong(executiveName))),
                new EmailAction("Open their record", link),
                words.note(OBJECTION_RECORDED_NOTE)));
    }

    /**
     * The morning's digest; its layout is the notification feature's, since only it knows what a task is. One goes per
     * workspace, so the subject names it: a person in two gets two that must not read the same.
     */
    public EmailMessage buildNotificationDigestEmail(String recipient, String date, String workspaceName,
                                                     EmailContent content) {
        String subject = workspaceName == null || workspaceName.isBlank()
                ? words.text(DAILY_DIGEST_SUBJECT, Map.of("date", date))
                : words.text(DAILY_DIGEST_WORKSPACE_SUBJECT,
                        Map.of("date", date, "workspaceName", workspaceName.strip()));
        return renderer.render(recipient, subject, content);
    }

    private static String escaped(String text) {
        return HtmlUtils.htmlEscape(text, "UTF-8");
    }

    private static String creditsLeftOf(long credits) {
        return credits == 1 ? "1 credit" : String.format(Locale.ENGLISH, "%,d credits", credits);
    }

    /** "an admin", "a member": the role name alone picks the text, so a role added later reads right too. */
    private static boolean startsWithVowel(String noun) {
        return !noun.isEmpty() && "aeiou".indexOf(Character.toLowerCase(noun.charAt(0))) >= 0;
    }

    /** The configured lifetime, so an email never promises seven days a deployment does not keep. */
    private String invitationLifetime() {
        long days = invitationTtl.toDays();
        if (days >= 1) {
            return days + (days == 1 ? " day" : " days");
        }
        long hours = Math.max(1, invitationTtl.toHours());
        return hours + (hours == 1 ? " hour" : " hours");
    }

    /** How an email greets a person: their first name, or "there" for one with no name on file. */
    public static String firstName(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            return "there";
        }
        return fullName.trim().split("\\s+")[0];
    }
}
