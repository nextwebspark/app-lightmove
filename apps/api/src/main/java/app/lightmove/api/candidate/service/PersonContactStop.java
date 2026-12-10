package app.lightmove.api.candidate.service;

import app.lightmove.api.candidate.constant.ConsentStatus;
import app.lightmove.api.candidate.constant.ConsentWithdrawal;
import app.lightmove.api.candidate.constant.ContactStopKind;
import app.lightmove.api.candidate.constant.PrivacyRequestKind;
import app.lightmove.api.candidate.constant.SuppressionReason;
import app.lightmove.api.candidate.model.ConsentProof;
import app.lightmove.api.candidate.model.Person;
import app.lightmove.api.candidate.model.PersonConsent;
import app.lightmove.api.candidate.model.PersonOptedOut;
import app.lightmove.api.candidate.model.PersonPrivacyRequested;
import app.lightmove.api.candidate.repository.PersonRepository;
import app.lightmove.api.core.audit.service.AuditService;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The one way contact with a person stops (#924, B16), whichever door they used; its announcement stops outreach in
 * the same transaction. An unreadable keyset refuses the whole stop ({@code SUPPRESSION_UNAVAILABLE}).
 *
 * <p>A stop is also a no to consent: every yes still standing is withdrawn with it, so an objector is never held on a
 * consent they took back. The two doors that are themselves a consent answer (Declined, on the page or recorded by
 * the team) withdraw in that answer's own words, and leave it to them. A one-click Unsubscribe is recorded as their
 * own withdrawal by email, never as one on their page.
 */
@Service
@RequiredArgsConstructor
public class PersonContactStop {

    private static final String PERSON_TARGET = "person";

    private final SuppressionListService suppression;
    private final PersonActivityRecorder activity;
    private final AuditService audit;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private final PersonRepository people;
    private final PersonConsentStore consents;
    private final CandidatePrivacySettingsService settings;
    private final ClientViewRefresh clientView;

    @Transactional(propagation = Propagation.MANDATORY)
    public void objectedOnPrivacyPage(Person person, HttpServletRequest request) {
        stop(person, ContactStopKind.OBJECTED_ON_PRIVACY_PAGE, null, false, ConsentWithdrawal.WITHDRAW_STANDING,
                request,
                new PersonPrivacyRequested(person.getWorkspaceId(), person.getId(), PrivacyRequestKind.OBJECTION));
    }

    /** Their Declined on a consent request or manage link: the answer itself withdraws what they had agreed to. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void declinedOnPrivacyPage(Person person, HttpServletRequest request) {
        stop(person, ContactStopKind.OBJECTED_ON_PRIVACY_PAGE, null, false, ConsentWithdrawal.LEFT_TO_ANSWER,
                request,
                new PersonPrivacyRequested(person.getWorkspaceId(), person.getId(), PrivacyRequestKind.OBJECTION));
    }

    /** {@code linkSenderUserId} hears of it when nobody owns the person; a link's first use is recorded regardless. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void optedOutByLink(Person person, UUID linkSenderUserId, boolean linkFirstUsed,
                               HttpServletRequest request) {
        UUID toldUserId = person.getOwnerUserId() != null ? person.getOwnerUserId() : linkSenderUserId;
        stop(person, ContactStopKind.OPTED_OUT_BY_EMAIL, null, linkFirstUsed, ConsentWithdrawal.WITHDRAW_STANDING,
                request,
                new PersonOptedOut(person.getWorkspaceId(), person.getId(), toldUserId));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void recordedByTeam(Person person, UUID actorUserId, HttpServletRequest request) {
        stop(person, ContactStopKind.RECORDED_BY_TEAM, actorUserId, false, ConsentWithdrawal.WITHDRAW_STANDING, request,
                teamObjection(person, actorUserId));
    }

    /** A Declined a colleague records in the consent popup: the recorded answer withdraws what they had agreed to. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void declineRecordedByTeam(Person person, UUID actorUserId, HttpServletRequest request) {
        stop(person, ContactStopKind.RECORDED_BY_TEAM, actorUserId, false, ConsentWithdrawal.LEFT_TO_ANSWER, request,
                teamObjection(person, actorUserId));
    }

    private static PersonPrivacyRequested teamObjection(Person person, UUID actorUserId) {
        return new PersonPrivacyRequested(person.getWorkspaceId(), person.getId(), PrivacyRequestKind.OBJECTION,
                actorUserId);
    }

    /** Recorded and announced only when something changed. */
    private void stop(Person person, ContactStopKind kind, UUID actorUserId, boolean recordRegardless,
                      ConsentWithdrawal withdrawal, HttpServletRequest request, Object announcement) {
        Instant now = clock.instant();
        boolean marked = person.markObjection(kind, actorUserId, now);
        int suppressed = suppression.suppressPerson(person, actorUserId, SuppressionReason.OBJECTED);
        // The consent triggers read the person's objection to decide who a client may see, so it is written first.
        people.flush();
        int withdrawn = withdrawal == ConsentWithdrawal.WITHDRAW_STANDING
                ? withdrawStandingConsents(person, kind, actorUserId, now) : 0;
        if (!recordRegardless && !marked && suppressed == 0 && withdrawn == 0) {
            return;
        }
        activity.record(person, null, actorUserId, kind.activityKind(), PersonActivityDetails.none());
        audit.event(kind.auditType())
                .actor(actorUserId).workspace(person.getWorkspaceId()).target(PERSON_TARGET, person.getId())
                .from(request)
                .detail("suppressionEntries", suppressed)
                .detail("consentsWithdrawn", withdrawn)
                .record();
        events.publishEvent(announcement);
        // A Declined's own caller refreshes after recording its answer (ClientViewRefresh.afterChoice).
        if (withdrawal == ConsentWithdrawal.WITHDRAW_STANDING) {
            clientView.refreshPositionsOf(person.getId());
        }
    }

    private int withdrawStandingConsents(Person person, ContactStopKind kind, UUID actorUserId, Instant now) {
        List<PersonConsent> standing = consents.consentsOf(person.getId()).stream()
                .filter(consent -> consent.status() == ConsentStatus.GIVEN)
                .toList();
        if (standing.isEmpty()) {
            return 0;
        }
        String noticeVersion = settings.settingsOf(person.getWorkspaceId()).noticeVersion();
        ConsentProof proof = ConsentProof.ofObjection(kind.withdrawalChannel(), noticeVersion);
        int withdrawn = 0;
        for (PersonConsent consent : standing) {
            if (!consents.withdrawStanding(consent.id(), person.getId(), now, noticeVersion, kind.withdrawalVia(),
                    kind.withdrawalChannel())) {
                continue;
            }
            consents.appendEvent(person.getWorkspaceId(), person.getId(), consent.id(), kind.withdrawalAction(),
                    ConsentStatus.WITHDRAWN, kind.withdrawalVia(), null, actorUserId, consent.wordingVersion(),
                    consent.wording(), now, proof);
            withdrawn++;
        }
        return withdrawn;
    }
}
