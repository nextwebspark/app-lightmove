package app.lightmove.api.candidate.service;

import app.lightmove.api.candidate.constant.ConsentAsk;
import app.lightmove.api.candidate.constant.ConsentChoice;
import app.lightmove.api.candidate.constant.ConsentPurpose;
import app.lightmove.api.core.email.render.IndefiniteArticle;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * What a person reads (#1267), word for word with the mockups and the SPA's preview ({@code consentPreview.ts}). Each
 * answer keeps the sentence it was given under and its version, so a later change of words never rewrites one: a
 * request about a position or future roles, and a renewal, are asked in {@link #VERSION} (V280); an older request per
 * purpose still in flight in {@link #PURPOSE_VERSION}.
 */
public final class ConsentWording {

    public static final String VERSION = "2026-12-06";
    public static final String PURPOSE_VERSION = "2026-12-02";

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
            .withZone(ZoneOffset.UTC);
    private static final String CONFIDENTIAL_CLIENT = "a confidential client";

    private ConsentWording() {
    }

    /** What a yes to future roles covers: the sentence a keep-on-file answer keeps. */
    public static String futureRolesSentenceOf(int keepOnFileMonths) {
        return "We would keep your details on file for %d months and contact you about other roles that may suit you."
                .formatted(keepOnFileMonths);
    }

    /** What a yes to this role covers: the sentence a position's answer keeps, being considered and being shown. */
    public static String thisRoleSentenceOf(String clientName, String roleTitle) {
        return ("We would consider you for %s role and share your profile with %s for it, while the search is open and "
                + "for 12 months after it closes.").formatted(IndefiniteArticle.before(roleTitle), clientOf(clientName));
    }

    /** An answer as the email's button and the page name it, broadest first in {@link ConsentAsk#choices()}. */
    public static String choiceLabelOf(ConsentAsk ask, ConsentChoice choice) {
        return switch (ask) {
            case POSITION -> switch (choice) {
                case ALL_ROLES -> "Yes – this role and future roles";
                case THIS_ROLE -> "Yes – this role only";
                case DECLINED -> "No – please don't contact me";
                case NONE -> throw new IllegalArgumentException("Not offered: " + choice);
            };
            case FUTURE_ROLES -> switch (choice) {
                case ALL_ROLES -> "Yes – keep me for future roles";
                case DECLINED -> "No – please don't contact me";
                case THIS_ROLE, NONE -> throw new IllegalArgumentException("Not offered: " + choice);
            };
            case RENEWAL -> switch (choice) {
                case ALL_ROLES -> "Yes, keep me";
                case NONE -> "Let it end";
                case THIS_ROLE, DECLINED -> throw new IllegalArgumentException("Not offered: " + choice);
            };
        };
    }

    /** The sentence under a purpose's heading on an older request per purpose ({@link #PURPOSE_VERSION}). */
    public static String sentenceOf(ConsentPurpose purpose, int keepOnFileMonths, String clientName, String roleTitle) {
        return switch (purpose) {
            case KEEP_ON_FILE -> "We would keep your details for %d months, so we can think of you when a suitable role "
                    .formatted(keepOnFileMonths) + "comes up.";
            case MANDATE -> "We would keep your details while this search for %s role is open, and for 12 months after it closes."
                    .formatted(IndefiniteArticle.before(roleTitle));
            case SHARE_WITH_CLIENT -> "We would like to send your profile to %s for %s role."
                    .formatted(clientOf(clientName), IndefiniteArticle.before(roleTitle));
            case MARKETING -> "Occasional emails from us about roles and the market. You can stop them at any time.";
        };
    }

    /** A renewal's sentence: the day they agreed, and the day a yes now keeps them until. */
    public static String renewalSentenceOf(Instant agreedAt, Instant renewedUntil) {
        return ("You agreed on %s that we could keep your details on file and contact you about other roles. If you say "
                + "yes, we keep them until %s.").formatted(dayOf(agreedAt), dayOf(renewedUntil));
    }

    /** One bullet of an older request email per purpose, after "We'd like your permission to:". */
    public static String askingOf(ConsentPurpose purpose, int keepOnFileMonths, String clientName, String roleTitle) {
        return switch (purpose) {
            case KEEP_ON_FILE -> "keep your details on file for future roles, for %d months".formatted(keepOnFileMonths);
            case MANDATE -> "consider you for %s role, while the search is open and for 12 months after it closes"
                    .formatted(IndefiniteArticle.before(roleTitle));
            case SHARE_WITH_CLIENT -> "share your profile with %s for %s role".formatted(clientOf(clientName),
                    IndefiniteArticle.before(roleTitle));
            case MARKETING -> "send you career and market updates";
        };
    }

    /** How a purpose is named beside its answer, on the confirmation and the manage page. */
    public static String labelOf(ConsentPurpose purpose, String clientName, String roleTitle) {
        return switch (purpose) {
            case KEEP_ON_FILE -> "Keep your details on file for future roles";
            case MANDATE -> "Consider you for %s role".formatted(IndefiniteArticle.before(roleTitle));
            case SHARE_WITH_CLIENT -> "Share your profile with %s for %s role".formatted(clientOf(clientName),
                    IndefiniteArticle.before(roleTitle));
            case MARKETING -> "Career and market updates";
        };
    }

    public static String dayOf(Instant instant) {
        return DAY.format(instant);
    }

    private static String clientOf(String clientName) {
        return clientName == null ? CONFIDENTIAL_CLIENT : clientName;
    }
}
