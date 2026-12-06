package app.lightmove.api.core.email.service;

import static org.assertj.core.api.Assertions.assertThat;

import app.lightmove.api.common.constant.AiDisclosure;
import app.lightmove.api.core.config.AuthSettings;
import app.lightmove.api.core.config.LightMoveProperties;
import app.lightmove.api.core.security.TestAuthSettings;
import app.lightmove.api.core.config.WebSettings;
import app.lightmove.api.core.email.constant.EmailWording;
import app.lightmove.api.core.email.constant.EmailSenderIdentity;
import app.lightmove.api.core.email.constant.PrivacyRequestEmailKind;
import app.lightmove.api.core.email.model.EmailMessage;
import app.lightmove.api.core.email.render.EmailAction;
import app.lightmove.api.core.email.render.EmailContent;
import java.lang.reflect.Method;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.util.unit.DataSize;

/**
 * Every template, built.
 *
 * <p>The point of building all of them is the sentences: a paragraph whose placeholders and phrases
 * disagree throws where it is formatted, which is inside the send — and a send sits in the middle of
 * signing up, inviting a colleague and seating a mandate. A template that cannot render must fail
 * here rather than there.
 */
class EmailTemplatesTest {

    private static final String BASE_URL = "https://beta.uncava.com";
    private static final String LINK = BASE_URL + "/auth/verify?token=abc123";
    private static final String PROJECT_LINK = BASE_URL + "/projects/8f2c";
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{[A-Za-z][A-Za-z0-9]*}");

    private final EmailTemplates templates = templatesWith(EmailWords.shipped());

    @Test
    @DisplayName("every one renders, subject and both bodies, under one brand")
    void allRender() {
        assertThat(everyEmail()).hasSize(13).allSatisfy(message -> {
            assertThat(message.subject()).isNotBlank();
            assertThat(message.textBody()).isNotBlank();
            assertThat(message.htmlBody())
                    .contains(BASE_URL + "/brand/uncava-mark-email-v1.png")
                    .contains(">UNCAVA</span>");
        });
    }

    @Test
    @DisplayName("a staff member seated on a mandate is told which one, by whom, and as what")
    void addedToProjectNamesTheMandate() {
        EmailMessage message = templates.buildAddedToProjectEmail("nadia@x.ae", "Nadia Rahman",
                "Alok Sharma", "Group CFO", "Meridian Energy", "RESEARCHER", PROJECT_LINK);

        assertThat(message.subject()).isEqualTo("You were added to the Group CFO search on Uncava");
        assertThat(message.textBody())
                .contains("Alok Sharma added you to the Group CFO search for Meridian Energy "
                        + "as a researcher.")
                .contains(PROJECT_LINK);
        assertThat(message.htmlBody()).contains("<strong>Group CFO</strong>");
    }

    @Test
    @DisplayName("an invitation reads 'an admin', and promises the lifetime the deployment keeps")
    void invitationArticleAndLifetime() {
        EmailMessage admin = templates.buildInvitationEmail("nadia@x.ae", "Alok Sharma", "Meridian",
                "ADMIN", BASE_URL + "/auth/accept-invite?token=t");
        EmailMessage member = templates.buildInvitationEmail("nadia@x.ae", "Alok Sharma", "Meridian",
                "MEMBER", BASE_URL + "/auth/accept-invite?token=t");

        assertThat(admin.textBody()).contains("as an admin.").doesNotContain("as a admin");
        assertThat(member.textBody()).contains("as a member.");
        assertThat(admin.textBody()).contains("This invitation expires in 7 days.");

        EmailTemplates shortLived = new EmailTemplates(new LightMoveProperties(
                withInvitationTtl(Duration.ofHours(36)), null,
                new WebSettings(BASE_URL, List.of(), "/auth/callback", 0, true, DataSize.ofMegabytes(2)),
                null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, null, null, null, null, null, null), EmailWords.shipped());
        assertThat(shortLived.buildClientInvitationEmail("nadia@x.ae", "Alok Sharma", "Meridian", "Acme",
                BASE_URL + "/auth/accept-invite?token=t").textBody())
                .contains("This invitation expires in 1 day.");
    }

    @Test
    @DisplayName("a reworded sentence is escaped in the HTML half, and its percent sign is a percent sign")
    void rewordedSentenceIsEscaped() {
        EmailTemplates reworded = templatesWith(text -> switch (text) {
            case VERIFICATION_BODY -> "Hi {firstName}, 100% ready & <set>. Yes, {firstName}: %s stays.";
            case VERIFICATION_SUBJECT -> "Confirm your\nUncava   email ";
            default -> text.shippedText();
        });

        EmailMessage message = reworded.buildVerificationEmail("nadia@x.ae", "Nadia Rahman", LINK);

        assertThat(message.textBody()).contains("Hi Nadia, 100% ready & <set>. Yes, Nadia: %s stays.");
        assertThat(message.htmlBody()).contains("Hi Nadia, 100% ready &amp; &lt;set&gt;. Yes, Nadia: %s stays.");
        assertThat(message.subject()).isEqualTo("Confirm your Uncava email");
    }

    @Test
    @DisplayName("every email, in every case it words differently, fills each placeholder its text names")
    void everyCaseFillsItsPlaceholders() {
        List<String> unfilled = new ArrayList<>();
        everyCaseOf(templates).forEach((call, message) -> {
            for (String part : List.of(message.subject(), message.textBody(), message.htmlBody())) {
                Matcher left = PLACEHOLDER.matcher(part);
                if (left.find()) {
                    unfilled.add(call + " leaves " + left.group());
                }
            }
        });

        assertThat(unfilled).isEmpty();
    }

    @Test
    @DisplayName("every text EmailWording lists is read by an email; the digest's own two by its composer")
    void everyTextIsRead() {
        Set<EmailWording> read = EnumSet.noneOf(EmailWording.class);
        everyCaseOf(templatesWith(text -> {
            read.add(text);
            return text.shippedText();
        }));

        assertThat(EnumSet.complementOf(EnumSet.copyOf(read)))
                .containsExactlyInAnyOrder(EmailWording.DAILY_DIGEST_GONE_QUIET_BODY, EmailWording.DAILY_DIGEST_NOTE);
    }

    private static EmailTemplates templatesWith(EmailWords words) {
        return new EmailTemplates(new LightMoveProperties(
                TestAuthSettings.production().auth(), null,
                new WebSettings(BASE_URL, List.of(), "/auth/callback", 0, true, DataSize.ofMegabytes(2)),
                null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, null, null, null, null, null, null), words);
    }

    /**
     * Each email built once per value of each argument, the others fixed: a role starting with a vowel or not, a day
     * count expired, today, one or several, a percentage below and at the urgent line, and every kind of an enum.
     */
    private static Map<String, EmailMessage> everyCaseOf(EmailTemplates templates) {
        Map<String, EmailMessage> built = new LinkedHashMap<>();
        for (Method build : EmailTemplates.class.getMethods()) {
            if (build.getReturnType() != EmailMessage.class) {
                continue;
            }
            Class<?>[] types = build.getParameterTypes();
            for (int varied = 0; varied < types.length; varied++) {
                for (Object value : casesOf(types[varied])) {
                    Object[] arguments = new Object[types.length];
                    for (int at = 0; at < types.length; at++) {
                        arguments[at] = at == varied ? value : casesOf(types[at]).getFirst();
                    }
                    built.put(build.getName() + Arrays.toString(arguments), invoke(build, templates, arguments));
                }
            }
        }
        return built;
    }

    private static List<?> casesOf(Class<?> type) {
        if (type == String.class) {
            return List.of("Nadia Rahman", "ADMIN", "LEAD");
        }
        if (type == long.class) {
            return List.of(5L, -1L, 0L, 1L);
        }
        if (type == int.class) {
            return List.of(80, 95);
        }
        if (type == List.class) {
            return List.of(List.of("Share your CV with the hiring company"));
        }
        if (type == EmailAction.class) {
            return List.of(new EmailAction("Buy credits", BASE_URL + "/settings/billing"));
        }
        if (type == EmailContent.class) {
            return List.of(EmailContent.of("Your day"));
        }
        if (type.isEnum()) {
            return List.of(type.getEnumConstants());
        }
        throw new IllegalStateException("No cases for an argument of type " + type.getName());
    }

    private static EmailMessage invoke(Method build, EmailTemplates templates, Object[] arguments) {
        try {
            return (EmailMessage) build.invoke(templates, arguments);
        } catch (ReflectiveOperationException failed) {
            throw new AssertionError(build.getName() + " could not be built", failed);
        }
    }

    private static AuthSettings withInvitationTtl(Duration ttl) {
        AuthSettings auth = TestAuthSettings.production().auth();
        return new AuthSettings(auth.jwt(), auth.cookie(), auth.lockout(), auth.rateLimit(), auth.extension(),
                auth.mfa(), auth.accessTokenTtl(), auth.refreshTokenTtl(), auth.verificationTokenTtl(),
                auth.passwordResetTokenTtl(), ttl, auth.oauthRequestTtl(), auth.requireVerifiedEmail(),
                auth.autoVerifyEmail(), auth.bcryptStrength(), auth.oauth());
    }

    @Test
    @DisplayName("a role change says so rather than repeating the welcome")
    void roleChangeReadsAsAChange() {
        EmailMessage message = templates.buildProjectRoleChangedEmail("nadia@x.ae", "Nadia Rahman",
                "Alok Sharma", "Group CFO", "Meridian Energy", "LEAD", PROJECT_LINK);

        assertThat(message.subject()).isEqualTo("Your role on the Group CFO search changed");
        assertThat(message.textBody()).contains("You are now a lead on it.");
    }

    @Test
    @DisplayName("a secret expiring is counted down, called today on its day, and expired only after it")
    void secretExpiryNamesTheDay() {
        assertThat(secretExpiryEmail(7).subject())
                .isEqualTo("Your Microsoft 365 app's client secret expires on 15 March 2031");
        assertThat(secretExpiryEmail(7).textBody()).contains("in 7 days");
        assertThat(secretExpiryEmail(0).subject()).isEqualTo("Your Microsoft 365 app's client secret expires today");
        assertThat(secretExpiryEmail(-1).subject()).isEqualTo("Your Microsoft 365 app's client secret has expired");
    }

    private EmailMessage secretExpiryEmail(long daysLeft) {
        return templates.buildIntegrationSecretExpiryEmail("n@x.ae", "Nadia Rahman", "Alac Partners",
                "Microsoft 365", "15 March 2031", daysLeft, BASE_URL + "/settings/integrations");
    }

    @Test
    @DisplayName("every notice, consent request, share request, renewal and confirmation is privacy mail (#1493)")
    void privacyMailTypesPickThePrivacySender() {
        String firm = "Meridian Search";
        String replyTo = "privacy@firm.example";
        String notice = "https://firm.example/privacy";
        List<EmailMessage> privacyMail = List.of(
                templates.buildPrivacyNoticeEmail("dana@x.ae", firm, replyTo, "LinkedIn", "legitimate interests",
                        LINK, notice),
                templates.buildConsentRequestEmail("dana@x.ae", "Dana Haddad", firm, replyTo, "LinkedIn",
                        List.of("keep your details on file for future roles"), LINK, notice, "12 December 2026"),
                templates.buildShareConsentRequestEmail("dana@x.ae", "Dana Haddad", firm, replyTo, "LinkedIn",
                        "Group CFO", null, LINK, notice, "12 December 2026"),
                templates.buildConsentRenewalEmail("dana@x.ae", firm, replyTo,
                        "Your consent to keep your details ends on 1 December 2026", "Dear Dana,\n\nIt ends soon.",
                        LINK, notice, "1 December 2026"),
                templates.buildConsentConfirmationEmail("dana@x.ae", "Dana Haddad", firm, replyTo,
                        "26 November 2026", List.of("Keep on file: yes"), LINK, "26 November 2027", notice));

        assertThat(privacyMail).allSatisfy(message -> {
            assertThat(message.senderIdentity()).isEqualTo(EmailSenderIdentity.PRIVACY);
            assertThat(message.senderName()).isEqualTo(firm);
            assertThat(message.replyTo()).isEqualTo(replyTo);
            assertThat(message.textBody()).contains(AiDisclosure.SENTENCE);
            assertThat(message.htmlBody()).contains(AiDisclosure.SENTENCE);
        });
    }

    @Test
    @DisplayName("sign-in, invitation, admin alerts and the sub-processor notice stay on the account sender (#1493)")
    void accountMailStaysOnTheAccountSender() {
        List<EmailMessage> accountMail = List.of(
                templates.buildVerificationEmail("nadia@x.ae", "Nadia Rahman", LINK),
                templates.buildPasswordResetEmail("nadia@x.ae", "Nadia Rahman", LINK),
                templates.buildInvitationEmail("nadia@x.ae", "Alok Sharma", "Meridian", "MEMBER", LINK),
                templates.buildPrivacyRequestEmail("nadia@x.ae", "Nadia Rahman", "Dana Haddad",
                        PrivacyRequestEmailKind.OBJECTION, LINK),
                templates.buildObjectionRecordedEmail("nadia@x.ae", "Nadia Rahman", "Alok Sharma", "Dana Haddad",
                        LINK),
                templates.buildSubprocessorNoticeEmail("nadia@x.ae", "Nadia Rahman", "Meridian", "Acme Mail",
                        "Email addresses", "Delivery", "United States", "1 January 2027", LINK, LINK));

        assertThat(accountMail).allSatisfy(message -> {
            assertThat(message.senderIdentity()).isEqualTo(EmailSenderIdentity.ACCOUNT);
            assertThat(message.senderName()).isNull();
        });
    }

    private List<EmailMessage> everyEmail() {
        return List.of(
                templates.buildVerificationEmail("n@x.ae", "Nadia Rahman", LINK),
                templates.buildPasswordResetEmail("n@x.ae", "Nadia Rahman", LINK),
                templates.buildAccountLockedEmail("n@x.ae", "Nadia Rahman", "14:30 today"),
                templates.buildPasswordChangedEmail("n@x.ae", "Nadia Rahman", LINK),
                templates.buildInvitationEmail("n@x.ae", "Alok Sharma", "Alac Partners", "MEMBER", LINK),
                templates.buildClientInvitationEmail("n@x.ae", "Alok Sharma", "Alac Partners",
                        "Meridian Energy", LINK),
                templates.buildRepresentativeAddedEmail("n@x.ae", "Nadia Rahman", "Alok Sharma",
                        "Alac Partners", "Meridian Energy"),
                templates.buildAttachedToMandateEmail("n@x.ae", "Nadia Rahman", "Alok Sharma",
                        "Meridian Energy", "Group CFO"),
                templates.buildAddedToProjectEmail("n@x.ae", "Nadia Rahman", "Alok Sharma", "Group CFO",
                        "Meridian Energy", "RESEARCHER", PROJECT_LINK),
                templates.buildProjectRoleChangedEmail("n@x.ae", "Nadia Rahman", "Alok Sharma",
                        "Group CFO", "Meridian Energy", "LEAD", PROJECT_LINK),
                secretExpiryEmail(7),
                secretExpiryEmail(0),
                secretExpiryEmail(-1));
    }
}
