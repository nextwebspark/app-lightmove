package app.lightmove.api.core.email.service;

import static app.lightmove.api.core.email.render.EmailPhrase.plain;
import static app.lightmove.api.core.email.render.EmailPhrase.strong;

import app.lightmove.api.common.constant.AiDisclosure;
import app.lightmove.api.core.config.LightMoveProperties;
import app.lightmove.api.core.email.constant.PrivacyRequestEmailKind;
import app.lightmove.api.core.email.model.EmailMessage;
import app.lightmove.api.core.email.model.UnsubscribeLink;
import app.lightmove.api.core.email.render.EmailAction;
import app.lightmove.api.core.email.render.EmailBlock;
import app.lightmove.api.core.email.render.EmailChoices;
import app.lightmove.api.core.email.render.EmailContent;
import app.lightmove.api.core.email.render.EmailNote;
import app.lightmove.api.core.email.render.EmailParagraph;
import app.lightmove.api.core.email.render.EmailRenderer;
import app.lightmove.api.core.email.render.IndefiniteArticle;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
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

    public EmailTemplates(LightMoveProperties properties) {
        this.renderer = new EmailRenderer(properties.web().baseUrl(), properties.legal().candidateNoticeUrl());
        this.invitationTtl = properties.auth().invitationTtl();
    }

    public EmailMessage buildVerificationEmail(String recipient, String recipientName, String verifyLink) {
        return renderer.render(recipient, "Confirm your Uncava email", EmailContent.of(
                "Confirm your email",
                EmailParagraph.of("Hi %s — confirm this address to carry on setting up your Uncava "
                                + "account. You will be signed in and taken straight to the next step.",
                        plain(firstName(recipientName))),
                new EmailAction("Confirm email", verifyLink),
                EmailNote.of("This link expires in 24 hours. If you didn't create a Uncava account, "
                        + "ignore this email — no account will be activated.")));
    }

    public EmailMessage buildPasswordResetEmail(String recipient, String recipientName, String resetLink) {
        return renderer.render(recipient, "Reset your Uncava password", EmailContent.of(
                "Reset your password",
                EmailParagraph.of("Hi %s — we received a request to reset your Uncava password.",
                        plain(firstName(recipientName))),
                new EmailAction("Reset password", resetLink),
                EmailNote.of("This link expires in 30 minutes and can be used once. If you didn't "
                        + "request this, ignore this email — your password is unchanged.")));
    }

    /** The only place a lockout is explained: login deliberately will not. No link, no token. */
    public EmailMessage buildAccountLockedEmail(String recipient, String recipientName, String lockedUntil) {
        return renderer.render(recipient, "Your Uncava account is temporarily locked", EmailContent.of(
                "Your account is temporarily locked",
                EmailParagraph.of("Hi %s — too many sign-in attempts failed, so we locked your Uncava "
                                + "account until %s. Signing in before then will be refused even with "
                                + "the right password.",
                        plain(firstName(recipientName)), strong(lockedUntil)),
                EmailNote.of("Resetting your password lifts the lock immediately. If none of these "
                        + "attempts were yours, reset it anyway — somebody knows your address and is "
                        + "guessing.")));
    }

    /** To the mailbox, the one channel an attacker who changed the password does not control. */
    public EmailMessage buildPasswordChangedEmail(String recipient, String recipientName, String resetLink) {
        return renderer.render(recipient, "Your Uncava password was changed", EmailContent.of(
                "Your password was changed",
                EmailParagraph.of("Hi %s — your Uncava password was just changed, and every other "
                        + "signed-in device was signed out.", plain(firstName(recipientName))),
                new EmailAction("Reset your password", resetLink),
                EmailNote.of("If this was you, nothing more to do. If it was not, reset your password "
                        + "now and tell your workspace admin.")));
    }

    /**
     * The last email the address gets from Uncava as this account: sent as the account is deleted, to the address it
     * had, since the row keeps none afterwards. No link — there is nothing left to sign in to.
     */
    public EmailMessage buildAccountDeletedEmail(String recipient, String recipientName) {
        return renderer.render(recipient, "Your Uncava account was deleted", EmailContent.of(
                "Your account was deleted",
                EmailParagraph.of("Hi %s — your Uncava account was deleted. You left every workspace you were in, "
                        + "and your sign-in, sessions, API keys and connected AI apps are gone.",
                        plain(firstName(recipientName))),
                EmailNote.of("What you added inside a workspace stays with that workspace. If you didn't delete "
                        + "your account, tell your workspace admin.")));
    }

    /** To the mailbox, as a password change is: a stolen session that turned it on would lock the owner out. */
    public EmailMessage buildTwoFactorEnabledEmail(String recipient, String recipientName, String securityLink) {
        return renderer.render(recipient, "Two-factor authentication is on for your Uncava account", EmailContent.of(
                "Two-factor authentication is on",
                EmailParagraph.of("Hi %s — signing in to Uncava now asks for a code from your authenticator "
                        + "app, and every other signed-in device was signed out.", plain(firstName(recipientName))),
                new EmailAction("Review your security settings", securityLink),
                EmailNote.of("If this was you, keep your recovery codes somewhere safe. If it was not, reset "
                        + "your password now and tell your workspace admin.")));
    }

    public EmailMessage buildTwoFactorDisabledEmail(String recipient, String recipientName, String resetLink) {
        return renderer.render(recipient, "Two-factor authentication is off for your Uncava account", EmailContent.of(
                "Two-factor authentication is off",
                EmailParagraph.of("Hi %s — signing in to Uncava no longer asks for a code, and every other "
                        + "signed-in device was signed out.", plain(firstName(recipientName))),
                new EmailAction("Reset your password", resetLink),
                EmailNote.of("If this was you, nothing more to do. If it was not, reset your password now "
                        + "and tell your workspace admin.")));
    }

    public EmailMessage buildInvitationEmail(String recipient, String inviterName, String workspaceName,
                                             String role, String acceptLink) {
        return renderer.render(recipient,
                "%s invited you to %s on Uncava".formatted(inviterName, workspaceName),
                EmailContent.of(
                        "%s invited you to %s".formatted(inviterName, workspaceName),
                        EmailParagraph.of("You've been invited to join the %s workspace on Uncava as %s.",
                                strong(workspaceName), plain(withArticle(role.toLowerCase()))),
                        new EmailAction("Accept invitation", acceptLink),
                        EmailNote.of("This invitation expires in %s.".formatted(invitationLifetime()))));
    }

    /** Framed around the client they represent: a read-only guest, not staff. */
    public EmailMessage buildClientInvitationEmail(String recipient, String inviterName, String workspaceName,
                                                   String clientName, String acceptLink) {
        return renderer.render(recipient,
                "%s invited you to the %s portal on Uncava".formatted(inviterName, clientName),
                EmailContent.of(
                        "%s invited you to the %s portal".formatted(inviterName, clientName),
                        EmailParagraph.of("%s works with %s on Uncava and has invited you to follow the "
                                        + "searches they are running for you. Set a password to open "
                                        + "your portal.",
                                plain(workspaceName), strong(clientName)),
                        new EmailAction("Open your portal", acceptLink),
                        EmailNote.of("This invitation expires in %s.".formatted(invitationLifetime()))));
    }

    /** A notice to an existing member; an external contact gets {@link #buildInvitationEmail} instead. */
    public EmailMessage buildRepresentativeAddedEmail(String recipient, String recipientName,
                                                      String adderName, String workspaceName,
                                                      String clientName) {
        return renderer.render(recipient, "You now represent %s on Uncava".formatted(clientName),
                EmailContent.of(
                        "You now represent %s".formatted(clientName),
                        EmailParagraph.of("Hi %s — %s added you as a representative for %s in the %s "
                                        + "workspace on Uncava. You'll see the mandates you're given "
                                        + "access to next time you sign in. Nothing to do — your "
                                        + "existing login already works.",
                                plain(firstName(recipientName)), plain(adderName), strong(clientName),
                                plain(workspaceName))));
    }

    /** Active representatives only: accepting an invitation already seats an INVITED one on every parked mandate. */
    public EmailMessage buildAttachedToMandateEmail(String recipient, String recipientName,
                                                    String adderName, String clientName,
                                                    String positionTitle) {
        return renderer.render(recipient,
                "The %s search was shared with you on Uncava".formatted(positionTitle),
                EmailContent.of(
                        "A search was shared with you",
                        EmailParagraph.of("Hi %s — %s gave you access to the %s search for %s on Uncava. "
                                        + "You'll find it in your portal next time you sign in. Nothing "
                                        + "to do — your existing login already works.",
                                plain(firstName(recipientName)), plain(adderName), strong(positionTitle),
                                strong(clientName))));
    }

    public EmailMessage buildAddedToProjectEmail(String recipient, String recipientName, String adderName,
                                                 String positionTitle, String clientName, String role,
                                                 String projectLink) {
        return renderer.render(recipient,
                "You were added to the %s search on Uncava".formatted(positionTitle),
                EmailContent.of(
                        "You were added to a search",
                        EmailParagraph.of("Hi %s — %s added you to the %s search for %s as %s.",
                                plain(firstName(recipientName)), plain(adderName), strong(positionTitle),
                                strong(clientName), plain(withArticle(role.toLowerCase()))),
                        new EmailAction("Open the search", projectLink),
                        EmailNote.of("You'll also find it under your projects next time you sign in.")));
    }

    public EmailMessage buildProjectRoleChangedEmail(String recipient, String recipientName, String actorName,
                                                     String positionTitle, String clientName, String role,
                                                     String projectLink) {
        return renderer.render(recipient,
                "Your role on the %s search changed".formatted(positionTitle),
                EmailContent.of(
                        "Your role on a search changed",
                        EmailParagraph.of("Hi %s — %s changed your role on the %s search for %s. "
                                        + "You are now %s %s on it.",
                                plain(firstName(recipientName)), plain(actorName), strong(positionTitle),
                                strong(clientName), plain(articleFor(role)), strong(role.toLowerCase())),
                        new EmailAction("Open the search", projectLink)));
    }

    /** To a workspace's admins, ahead of its own OAuth app's client secret lapsing and on the day it does. */
    public EmailMessage buildIntegrationSecretExpiryEmail(String recipient, String recipientName, String workspaceName,
                                                          String providerName, String expiresOn, long daysLeft,
                                                          String settingsLink) {
        boolean expired = daysLeft < 0;
        String subject = expired
                ? "Your %s app's client secret has expired".formatted(providerName)
                : daysLeft == 0
                        ? "Your %s app's client secret expires today".formatted(providerName)
                        : "Your %s app's client secret expires on %s".formatted(providerName, expiresOn);
        EmailParagraph lead = expired
                ? EmailParagraph.of("Hi %s — the client secret of %s's own %s app expired on %s. Mail, calendars "
                                + "and links that go through it stop working until a new secret is saved.",
                        plain(firstName(recipientName)), strong(workspaceName), plain(providerName), strong(expiresOn))
                : daysLeft == 0
                ? EmailParagraph.of("Hi %s — the client secret of %s's own %s app expires today, %s. When it "
                                + "does, mail, calendars and links that go through it stop working until a new "
                                + "secret is saved.",
                        plain(firstName(recipientName)), strong(workspaceName), plain(providerName), strong(expiresOn))
                : EmailParagraph.of("Hi %s — the client secret of %s's own %s app expires on %s, in %s %s. "
                                + "When it does, mail, calendars and links that go through it stop working until "
                                + "a new secret is saved.",
                        plain(firstName(recipientName)), strong(workspaceName), plain(providerName), strong(expiresOn),
                        plain(String.valueOf(daysLeft)), plain(daysLeft == 1 ? "day" : "days"));
        return renderer.render(recipient, subject, EmailContent.of(
                expired ? "A client secret has expired" : daysLeft == 0 ? "A client secret expires today"
                        : "A client secret expires soon",
                lead,
                new EmailAction("Open Integrations", settingsLink),
                EmailNote.of("Create a new secret in the provider's console, then paste it and its new expiry "
                        + "date into Settings → Integrations. You get this because you manage the workspace.")));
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
                "%d%% of this month's contact credits used".formatted(usedPercent), EmailContent.of(
                        urgent ? "Contact credits are nearly gone" : "Contact credits are running low",
                        EmailParagraph.of("Hi %s — %s has used %s of this month's contact credits: %s left until "
                                        + "they reset on %s.%s",
                                plain(firstName(recipientName)), strong(workspaceName),
                                strong(usedPercent + "%"), strong(creditsLeftOf(creditsLeft)), strong(resetsOn),
                                plain(urgent ? " Once they are gone, Find email and Find phone stop until then." : "")),
                        moreCredits,
                        EmailNote.of("You get this because you manage billing for the workspace.")));
    }

    public EmailMessage buildContactCreditsUsedUpEmail(String recipient, String recipientName, String workspaceName,
                                                       String resetsOn, EmailAction moreCredits) {
        return renderer.render(recipient, "Contact credits used up", EmailContent.of(
                "Contact credits used up",
                EmailParagraph.of("Hi %s — %s has no contact credits left, so Find email and Find phone are "
                                + "paused until the credits reset on %s, or until more are added.",
                        plain(firstName(recipientName)), strong(workspaceName), strong(resetsOn)),
                moreCredits,
                EmailNote.of("You get this because you manage billing for the workspace.")));
    }

    /** Once per failed invoice: Stripe retries the card on its own, and each attempt is another event. */
    public EmailMessage buildPaymentFailedEmail(String recipient, String recipientName, String workspaceName,
                                                long graceDays, String billingLink) {
        return renderer.render(recipient, "Your Uncava payment failed", EmailContent.of(
                "A payment failed",
                EmailParagraph.of("Hi %s — the latest payment for %s's Uncava subscription did not go through. "
                                + "Update the card from Settings → Billing and the invoice is retried.",
                        plain(firstName(recipientName)), strong(workspaceName)),
                EmailParagraph.of("If it is still unpaid after %s %s, no new month of contact credits is granted "
                                + "until it is.",
                        plain(String.valueOf(graceDays)), plain(graceDays == 1 ? "day" : "days")),
                new EmailAction("Open billing", billingLink),
                EmailNote.of("You get this because you manage billing for the workspace.")));
    }

    /** Once per pack bought, a week before what is left of it lapses. */
    public EmailMessage buildPurchasedCreditsExpiringEmail(String recipient, String recipientName,
                                                           String workspaceName, long credits, String expiresOn,
                                                           String billingLink) {
        return renderer.render(recipient, "Bought contact credits expire on %s".formatted(expiresOn),
                EmailContent.of(
                        "Bought credits expire soon",
                        EmailParagraph.of("Hi %s — %s of the contact credits %s bought expire on %s. Bought credits "
                                        + "are spent after the month's plan credits, so they lapse unless lookups "
                                        + "run past the plan's before then.",
                                plain(firstName(recipientName)), strong(creditsLeftOf(credits)),
                                strong(workspaceName), strong(expiresOn)),
                        new EmailAction("Open billing", billingLink),
                        EmailNote.of("You get this because you manage billing for the workspace.")));
    }

    /** Once per trial, a few days before it ends. */
    public EmailMessage buildTrialEndingEmail(String recipient, String recipientName, String workspaceName,
                                              String endsOn, String billingLink) {
        return renderer.render(recipient, "Your Uncava trial ends on %s".formatted(endsOn), EmailContent.of(
                "Your trial ends soon",
                EmailParagraph.of("Hi %s — %s's Uncava trial ends on %s. Choose a plan before then and your team "
                                + "keeps finding contacts, searching and using AI without a break.",
                        plain(firstName(recipientName)), strong(workspaceName), strong(endsOn)),
                new EmailAction("Choose a plan", billingLink),
                EmailNote.of("You get this because you manage billing for the workspace.")));
    }

    /** Once per trial, the day it ends unpaid. */
    public EmailMessage buildTrialEndedEmail(String recipient, String recipientName, String workspaceName,
                                             String billingLink) {
        return renderer.render(recipient, "Your Uncava trial has ended", EmailContent.of(
                "Your trial has ended",
                EmailParagraph.of("Hi %s — %s's Uncava trial has ended. Everything your team mapped is still there; "
                                + "finding contacts, searching and AI resume once a plan is chosen.",
                        plain(firstName(recipientName)), strong(workspaceName)),
                new EmailAction("Choose a plan", billingLink),
                EmailNote.of("You get this because you manage billing for the workspace.")));
    }

    /** To whoever started a whole-workspace export, once its zip is built. */
    public EmailMessage buildWorkspaceExportReadyEmail(String recipient, String recipientName, String workspaceName,
                                                       String expiresOn, String dataLink) {
        return renderer.render(recipient, "Your Uncava export is ready", EmailContent.of(
                "Your export is ready",
                EmailParagraph.of("Hi %s — the export of everything in %s is ready. Download it from Settings → Data "
                                + "& retention before %s, when it is deleted.",
                        plain(firstName(recipientName)), strong(workspaceName), strong(expiresOn)),
                new EmailAction("Open Data & retention", dataLink),
                EmailNote.of("Only an admin can download it, and every download is recorded in the audit log.")));
    }

    /**
     * To whoever deleted the workspace, once its grace period is over and everything is gone. Nobody can sign in to it
     * by then, so the certificate's id and hash travel here rather than behind a link.
     */
    public EmailMessage buildWorkspacePurgedEmail(String recipient, String workspaceName, String purgedOn,
                                                  String certificateId, long rows, long files, String sha256) {
        return renderer.render(recipient, "%s has been permanently deleted".formatted(workspaceName),
                EmailContent.of(
                        "Your workspace is deleted for good",
                        EmailParagraph.of("Everything %s held in Uncava was permanently deleted on %s: "
                                        + "%s and %s, including positions, candidates, notes, documents and "
                                        + "recordings.",
                                strong(workspaceName), strong(purgedOn),
                                plain(String.format(Locale.ENGLISH, rows == 1 ? "%,d record" : "%,d records", rows)),
                                plain(String.format(Locale.ENGLISH, files == 1 ? "%,d file" : "%,d files", files))),
                        EmailParagraph.of("Deletion certificate %s, SHA-256 %s. Uncava keeps the certificate, so "
                                        + "this one can be checked against it.",
                                plain(certificateId), plain(sha256)),
                        EmailNote.of("The audit trail and billing records are kept by id and name no one. Copies "
                                + "in Uncava's backups age out on their usual schedule.")));
    }

    /** A task someone else put on the recipient, still unread in the bell after the email delay. */
    public EmailMessage buildTaskAssignedEmail(String recipient, String recipientName, String actorName,
                                               String taskTitle, String executiveName, String positionTitle,
                                               String due, String link) {
        return renderer.render(recipient, "%s assigned you: %s".formatted(actorName, taskTitle), EmailContent.of(
                "A task for you",
                EmailParagraph.of("Hi %s — %s assigned you %s on %s for the %s search, due %s.",
                        plain(firstName(recipientName)), plain(actorName), strong(taskTitle), strong(executiveName),
                        plain(positionTitle), strong(due)),
                new EmailAction("Open the task", link),
                EmailNote.of("You get this because it was still unread in Uncava. Change what Uncava emails you "
                        + "in Settings → Notifications.")));
    }

    /** A mention in a note, still unread after the email delay. Names the note and never quotes it. */
    public EmailMessage buildMentionedEmail(String recipient, String recipientName, String actorName,
                                            String executiveName, String positionTitle, String link) {
        return renderer.render(recipient, "%s mentioned you in a note".formatted(actorName), EmailContent.of(
                "You were mentioned",
                EmailParagraph.of("Hi %s — %s mentioned you in a note on %s for the %s search.",
                        plain(firstName(recipientName)), plain(actorName), strong(executiveName),
                        plain(positionTitle)),
                new EmailAction("Read the note", link),
                EmailNote.of("Notes stay in Uncava, so this email doesn't carry it. Change what Uncava emails you "
                        + "in Settings → Notifications.")));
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
        String first = firstName(recipientName);
        return switch (kind) {
            case COPY -> renderer.render(recipient, "A candidate asked for a copy of their data", EmailContent.of(
                    "A candidate asked for their data",
                    EmailParagraph.of("Hi %s — %s asked, from their privacy page, for a copy of what your workspace "
                            + "holds about them. Answer within one month.", plain(first), strong(executiveName)),
                    new EmailAction("Open their record", link),
                    EmailNote.of("Export everything held from the ⋯ menu on their record, then send it to them.")));
            case DELETION -> renderer.render(recipient, "A candidate asked for their data to be deleted",
                    EmailContent.of("A candidate asked to be deleted",
                            EmailParagraph.of("Hi %s — %s asked, from their privacy page, for what your workspace "
                                            + "holds about them to be deleted. Answer within one month.",
                                    plain(first), strong(executiveName)),
                            new EmailAction("Open their record", link),
                            EmailNote.of("Delete them permanently from the ⋯ menu on their record, or tell them "
                                    + "what you must keep and why.")));
            case OBJECTION -> renderer.render(recipient, "A candidate objected to being contacted", EmailContent.of(
                    "A candidate objected",
                    EmailParagraph.of("Hi %s — %s objected, from their privacy page, to your workspace holding and "
                                    + "using their details. They are marked do not contact and on your suppression "
                                    + "list.", plain(first), strong(executiveName)),
                    new EmailAction("Open their record", link)));
        };
    }

    /** To every admin, a week before a privacy request is due. */
    public EmailMessage buildPrivacyRequestDueEmail(String recipient, String recipientName, String executiveName,
                                                    String dueOn, String link) {
        return renderer.render(recipient, "A privacy request is due in a week", EmailContent.of(
                "A privacy request is due soon",
                EmailParagraph.of("Hi %s — %s's privacy request is due on %s. Answer it, or mark it answered once you "
                        + "have.", plain(firstName(recipientName)), strong(executiveName), plain(dueOn)),
                new EmailAction("Open privacy requests", link)));
    }

    /** To each other admin, when a colleague records that a person asked not to be contacted (B16). */
    public EmailMessage buildObjectionRecordedEmail(String recipient, String recipientName, String colleagueName,
                                                    String executiveName, String link) {
        return renderer.render(recipient, "A candidate asked not to be contacted", EmailContent.of(
                "A candidate asked not to be contacted",
                EmailParagraph.of("Hi %s — %s recorded that %s asked not to be contacted. They are marked do not "
                                + "contact and on your suppression list, and every email to them has stopped.",
                        plain(firstName(recipientName)), plain(colleagueName), strong(executiveName)),
                new EmailAction("Open their record", link),
                EmailNote.of("Only an admin can lift it, from the suppression list in Settings.")));
    }

    /**
     * The morning's digest; its layout is the notification feature's, since only it knows what a task is. One goes per
     * workspace, so the subject names it: a person in two gets two that must not read the same.
     */
    public EmailMessage buildNotificationDigestEmail(String recipient, String date, String workspaceName,
                                                     EmailContent content) {
        String subject = workspaceName == null || workspaceName.isBlank() ? "Your Uncava day — %s".formatted(date)
                : "Your Uncava day — %s · %s".formatted(date, workspaceName.strip());
        return renderer.render(recipient, subject, content);
    }

    private static String escaped(String text) {
        return HtmlUtils.htmlEscape(text, "UTF-8");
    }

    private static String creditsLeftOf(long credits) {
        return credits == 1 ? "1 credit" : String.format(Locale.ENGLISH, "%,d credits", credits);
    }

    /** "an admin", "a member": the role name alone decides, so a role added later reads right too. */
    private static String withArticle(String noun) {
        return articleFor(noun) + " " + noun;
    }

    private static String articleFor(String noun) {
        return !noun.isEmpty() && "aeiou".indexOf(Character.toLowerCase(noun.charAt(0))) >= 0 ? "an" : "a";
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
