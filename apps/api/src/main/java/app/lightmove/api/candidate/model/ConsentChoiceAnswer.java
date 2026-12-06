package app.lightmove.api.candidate.model;

import app.lightmove.api.candidate.constant.ConsentChoice;
import app.lightmove.api.candidate.constant.ConsentPurpose;
import app.lightmove.api.candidate.constant.ConsentStatus;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** One consent row a choice writes (V280), mapped the same for a colleague's record and the person's own page. */
public record ConsentChoiceAnswer(ConsentPurpose purpose, UUID projectId, ConsentStatus status, Instant validUntil) {

    /** None clears a yes to every role and the yes on each position named, never a position left unnamed. */
    public static List<ConsentChoiceAnswer> of(ConsentChoice choice, List<PersonConsent> held,
                                               List<ShareTarget> positions, Instant keepOnFileUntil, Instant now) {
        List<ConsentChoiceAnswer> answers = new ArrayList<>();
        switch (choice) {
            case ALL_ROLES -> {
                Instant running = held.stream()
                        .filter(consent -> consent.purpose() == ConsentPurpose.KEEP_ON_FILE && consent.isLiveAt(now))
                        .map(PersonConsent::validUntil).filter(Objects::nonNull).findFirst().orElse(null);
                answers.add(new ConsentChoiceAnswer(ConsentPurpose.KEEP_ON_FILE, null, ConsentStatus.GIVEN,
                        running != null && running.isAfter(keepOnFileUntil) ? running : keepOnFileUntil));
                positions.forEach(position -> answers.add(givenFor(position)));
            }
            case THIS_ROLE -> {
                positions.forEach(position -> answers.add(givenFor(position)));
                if (held.stream().anyMatch(consent -> consent.purpose() == ConsentPurpose.KEEP_ON_FILE
                        && consent.isLiveAt(now))) {
                    answers.add(new ConsentChoiceAnswer(ConsentPurpose.KEEP_ON_FILE, null, ConsentStatus.WITHDRAWN,
                            null));
                }
            }
            case DECLINED -> {
                answers.add(refusalOf(held, ConsentPurpose.KEEP_ON_FILE, null));
                positions.forEach(position -> answers.add(refusalOf(held, ConsentPurpose.MANDATE,
                        position.projectId())));
                held.stream()
                        .filter(consent -> consent.status() == ConsentStatus.GIVEN)
                        .filter(consent -> answers.stream().noneMatch(answer -> answer.isFor(consent)))
                        .forEach(consent -> answers.add(new ConsentChoiceAnswer(consent.purpose(),
                                consent.projectId(), ConsentStatus.WITHDRAWN, null)));
            }
            case NONE -> {
                Set<UUID> named = positions.stream().map(ShareTarget::projectId).collect(Collectors.toSet());
                held.stream()
                        .filter(consent -> consent.status() == ConsentStatus.GIVEN)
                        .filter(consent -> consent.purpose() == ConsentPurpose.KEEP_ON_FILE
                                || consent.purpose() == ConsentPurpose.MANDATE && named.contains(consent.projectId()))
                        .forEach(consent -> answers.add(new ConsentChoiceAnswer(consent.purpose(),
                                consent.projectId(), ConsentStatus.CLEARED, null)));
            }
        }
        return answers;
    }

    public boolean isFor(PersonConsent consent) {
        return purpose == consent.purpose() && Objects.equals(projectId, consent.projectId());
    }

    /** While the position is open, and 12 months after it closes (E1); one already closed runs from its close. */
    private static ConsentChoiceAnswer givenFor(ShareTarget position) {
        return new ConsentChoiceAnswer(ConsentPurpose.MANDATE, position.projectId(), ConsentStatus.GIVEN,
                position.archivedAt() == null ? null : ConsentClocks.afterPositionCloses(position.archivedAt()));
    }

    /** A yes they had becomes withdrawn; anything else, a no. */
    private static ConsentChoiceAnswer refusalOf(List<PersonConsent> held, ConsentPurpose purpose, UUID projectId) {
        boolean given = held.stream().anyMatch(consent -> consent.purpose() == purpose
                && Objects.equals(consent.projectId(), projectId) && consent.status() == ConsentStatus.GIVEN);
        return new ConsentChoiceAnswer(purpose, projectId, given ? ConsentStatus.WITHDRAWN : ConsentStatus.DECLINED,
                null);
    }
}
