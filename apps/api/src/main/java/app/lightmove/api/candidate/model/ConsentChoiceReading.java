package app.lightmove.api.candidate.model;

import app.lightmove.api.candidate.constant.ConsentChoiceStanding;
import app.lightmove.api.candidate.constant.ConsentPurpose;
import app.lightmove.api.candidate.constant.ConsentStatus;
import java.time.Instant;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Where a person's answers leave them (V280) on one position, or across every position when none is named, and the
 * answer that decides it. Declined is their objection and nothing else: a no row without one (a lifted objection, a
 * pre-V280 no to keeping them on file) leaves only the live yeses to read.
 */
public record ConsentChoiceReading(ConsentChoiceStanding standing, PersonConsent decidedBy) {

    private static final Set<ConsentStatus> ANSWERED = EnumSet.of(ConsentStatus.GIVEN, ConsentStatus.DECLINED,
            ConsentStatus.WITHDRAWN, ConsentStatus.CLEARED, ConsentStatus.EXPIRED);

    /** {@code projectId} null reads the person as a whole, where only a no to keeping them on file is a no. */
    public static ConsentChoiceReading of(boolean objected, List<PersonConsent> consents, UUID projectId,
                                          Instant now) {
        PersonConsent lastAnswer = consents.stream()
                .filter(consent -> isKeepOnFile(consent) || isForPosition(consent, projectId))
                .filter(consent -> consent.answeredAt() != null && ANSWERED.contains(consent.status()))
                .max(Comparator.comparing(PersonConsent::answeredAt))
                .orElse(null);
        if (objected) {
            return new ConsentChoiceReading(ConsentChoiceStanding.DECLINED,
                    lastAnswer != null && isRefusal(lastAnswer) ? lastAnswer : null);
        }
        PersonConsent keptOnFile = latestLive(consents, ConsentChoiceReading::isKeepOnFile, now);
        if (keptOnFile != null) {
            return new ConsentChoiceReading(ConsentChoiceStanding.ALL_ROLES, keptOnFile);
        }
        PersonConsent forThisRole = latestLive(consents,
                consent -> consent.purpose() == ConsentPurpose.MANDATE
                        && (projectId == null || projectId.equals(consent.projectId())), now);
        if (forThisRole != null) {
            return new ConsentChoiceReading(ConsentChoiceStanding.THIS_ROLE, forThisRole);
        }
        PersonConsent asking = consents.stream()
                .filter(consent -> consent.isOpenAt(now) && consent.purpose() != ConsentPurpose.MARKETING)
                .filter(consent -> isKeepOnFile(consent) || projectId == null
                        || projectId.equals(consent.projectId()))
                .max(Comparator.comparing(PersonConsent::requestExpiresAt))
                .orElse(null);
        return asking != null ? new ConsentChoiceReading(ConsentChoiceStanding.ASKED, asking)
                : new ConsentChoiceReading(ConsentChoiceStanding.NONE, null);
    }

    /** The positions a yes to named roles stands on now. */
    public static List<UUID> positionsForThisRole(List<PersonConsent> consents, Instant now) {
        return consents.stream()
                .filter(consent -> consent.purpose() == ConsentPurpose.MANDATE && consent.isLiveAt(now))
                .map(PersonConsent::projectId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
    }

    /** When the deciding answer was given; an objection with no answer behind it is dated by {@code objectedAt}. */
    public Instant answeredAt(Instant objectedAt) {
        if (standing == ConsentChoiceStanding.ASKED) {
            return null;
        }
        return decidedBy != null ? decidedBy.answeredAt()
                : standing == ConsentChoiceStanding.DECLINED ? objectedAt : null;
    }

    /** When a yes runs out or an open request lapses; null for a no, and for a yes lasting while a position is open. */
    public Instant endsAt() {
        if (decidedBy == null) {
            return null;
        }
        return switch (standing) {
            case ALL_ROLES, THIS_ROLE -> decidedBy.validUntil();
            case ASKED -> decidedBy.requestExpiresAt();
            case DECLINED, NONE -> null;
        };
    }

    private static boolean isKeepOnFile(PersonConsent consent) {
        return consent.purpose() == ConsentPurpose.KEEP_ON_FILE;
    }

    private static boolean isForPosition(PersonConsent consent, UUID projectId) {
        return projectId != null && consent.purpose() == ConsentPurpose.MANDATE
                && projectId.equals(consent.projectId());
    }

    private static boolean isRefusal(PersonConsent consent) {
        return consent.status() == ConsentStatus.DECLINED || consent.status() == ConsentStatus.WITHDRAWN;
    }

    private static PersonConsent latestLive(List<PersonConsent> consents,
                                            Predicate<PersonConsent> kind, Instant now) {
        return consents.stream()
                .filter(kind)
                .filter(consent -> consent.isLiveAt(now))
                .max(Comparator.comparing(PersonConsent::answeredAt, Comparator.nullsFirst(Comparator.naturalOrder())))
                .orElse(null);
    }
}
