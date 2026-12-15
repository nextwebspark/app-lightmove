package app.lightmove.api.candidate.service;

import app.lightmove.api.candidate.constant.ConsentAsk;
import app.lightmove.api.candidate.constant.ConsentChoice;
import app.lightmove.api.candidate.constant.ConsentEventAction;
import app.lightmove.api.candidate.constant.ConsentEventVia;
import app.lightmove.api.candidate.constant.ConsentPurpose;
import app.lightmove.api.candidate.constant.ConsentStatus;
import app.lightmove.api.candidate.constant.ContactKind;
import app.lightmove.api.candidate.constant.PersonActivityKind;
import app.lightmove.api.candidate.constant.PrivacyLinkPurpose;
import app.lightmove.api.candidate.constant.PrivacyRequestKind;
import app.lightmove.api.candidate.dto.ConsentAnswerRequest;
import app.lightmove.api.candidate.dto.ConsentAnswersRequest;
import app.lightmove.api.candidate.dto.PrivacyPageConsentResponse;
import app.lightmove.api.candidate.dto.PrivacyPageResponse;
import app.lightmove.api.candidate.model.CandidateCompensation;
import app.lightmove.api.candidate.model.CandidateContact;
import app.lightmove.api.candidate.model.CandidatePrivacySettings;
import app.lightmove.api.candidate.model.ConsentAnswered;
import app.lightmove.api.candidate.model.ConsentChoiceAnswer;
import app.lightmove.api.candidate.model.Person;
import app.lightmove.api.candidate.model.ConsentClocks;
import app.lightmove.api.candidate.model.ConsentProof;
import app.lightmove.api.candidate.model.PersonConsent;
import app.lightmove.api.candidate.model.PersonOptedOut;
import app.lightmove.api.candidate.model.PersonPrivacyRequested;
import app.lightmove.api.candidate.model.ShareTarget;
import app.lightmove.api.candidate.repository.PersonRepository;
import app.lightmove.api.common.constant.ApiValueEnum;
import app.lightmove.api.core.audit.constant.ProjectEventType;
import app.lightmove.api.core.audit.service.AuditService;
import app.lightmove.api.core.config.LightMoveProperties;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.ratelimit.service.RateLimitGuard;
import app.lightmove.api.core.security.token.Tokens;
import app.lightmove.api.core.tenant.ResolvedRow;
import app.lightmove.api.core.tenant.TenantResolvers;
import app.lightmove.api.core.tenant.WorkspaceScope;
import jakarta.servlet.http.HttpServletRequest;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The public page a privacy notice links to (#923). No session: the token names one person in one workspace, so the
 * workspace is resolved from its hash first (V218's resolver) and everything else is read under that workspace's
 * fence. An objection is acted on at once; a copy or a deletion is a request the firm's admins answer. Reading the page
 * never records anything: a mail scanner opens every link in an email, so only a POST answers.
 */
@Service
public class PrivacyPageService {

    private static final String PERSON_TARGET = "person";
    private static final Set<ConsentPurpose> CHOICE_PURPOSES = EnumSet.of(ConsentPurpose.KEEP_ON_FILE,
            ConsentPurpose.MANDATE);

    /** A second click on the same request within a day tells nobody again. */
    private static final Duration REPEAT_WINDOW = Duration.ofDays(1);

    private final TenantResolvers resolvers;
    private final RateLimitGuard rateLimit;
    private final NamedParameterJdbcTemplate jdbc;
    private final PersonRepository people;
    private final CandidatePrivacySettingsService settings;
    private final PersonContactStop contactStop;
    private final PersonActivityRecorder activity;
    private final AuditService audit;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private final TransactionTemplate transactions;
    private final PersonConsentStore consents;
    private final ConsentConfirmations confirmations;
    private final ShareTargets shareTargets;
    private final ClientViewRefresh clientView;
    private final PrivacyRequestService privacyRequests;
    private final String candidateNoticeUrl;

    public PrivacyPageService(TenantResolvers resolvers, RateLimitGuard rateLimit, NamedParameterJdbcTemplate jdbc,
                              PersonRepository people, CandidatePrivacySettingsService settings,
                              PersonContactStop contactStop, PersonActivityRecorder activity, AuditService audit,
                              ApplicationEventPublisher events, Clock clock,
                              PlatformTransactionManager transactionManager, PersonConsentStore consents,
                              ConsentConfirmations confirmations, ShareTargets shareTargets,
                              ClientViewRefresh clientView, PrivacyRequestService privacyRequests,
                              LightMoveProperties properties) {
        this.resolvers = resolvers;
        this.rateLimit = rateLimit;
        this.jdbc = jdbc;
        this.people = people;
        this.settings = settings;
        this.contactStop = contactStop;
        this.activity = activity;
        this.audit = audit;
        this.events = events;
        this.clock = clock;
        this.transactions = new TransactionTemplate(transactionManager);
        this.consents = consents;
        this.confirmations = confirmations;
        this.shareTargets = shareTargets;
        this.clientView = clientView;
        this.privacyRequests = privacyRequests;
        this.candidateNoticeUrl = properties.legal().candidateNoticeUrl();
    }

    public PrivacyPageResponse open(String token, HttpServletRequest request) {
        String tokenHash = Tokens.hash(token);
        rateLimit.checkPrivacyPageOpen(tokenHash, request);
        return inLinksWorkspace(tokenHash, link -> {
            CandidatePrivacySettings firm = settings.settingsOf(link.workspaceId());
            if (link.isExpired(clock.instant())) {
                return new PrivacyPageResponse(true, firm.controllerName(), firm.privacyContactEmail(),
                        firm.noticeUrl(), null, null, null, List.of(), link.expiresAt(), link.purpose().value(),
                        List.of(), candidateNoticeUrl, null, List.of(), null);
            }
            jdbc.update("UPDATE app_lm_person_privacy_link SET last_opened_at = now() WHERE id = :id",
                    new MapSqlParameterSource("id", link.id()));
            Person person = people.requireInWorkspace(link.personId(), link.workspaceId());
            List<PersonConsent> shown = consentsOn(link, person);
            Map<UUID, ConsentStatus> answeredHere = link.purpose() == PrivacyLinkPurpose.CONSENT
                    ? consents.answersOnLink(link.id()) : Map.of();
            ChoicesOnPage choices = choicesOn(link, shown, answeredHere);
            return new PrivacyPageResponse(false, firm.controllerName(), firm.privacyContactEmail(), firm.noticeUrl(),
                    PersonPrivacyService.basisOf(person, firm).value(), person.getSource().value(),
                    person.getCreatedAt(), categoriesOf(person), link.expiresAt(), link.purpose().value(),
                    consentsShownOn(link, shown, answeredHere, firm), candidateNoticeUrl,
                    choices.ask() == null ? null : choices.ask().value(),
                    choices.choices().stream().map(ConsentChoice::value).toList(),
                    choices.choice() == null ? null : choices.choice().value());
        });
    }

    /**
     * What the person sent: {@code choice}, one of the answers their request or manage link offered (V280), or an older
     * page's answers per purpose, still taken for one release.
     */
    public void answer(String token, ConsentAnswersRequest body, HttpServletRequest request) {
        if (body.choice() != null) {
            answerChoice(token, body.choice(), request);
            return;
        }
        if (body.answers() == null || body.answers().isEmpty()) {
            throw ApiException.withField(ErrorCode.VALIDATION_FAILED, "choice", "Choose an answer");
        }
        answerEach(token, body.answers(), request);
    }

    /** Do not contact, and the suppression list as an objection, so no door files them again. Asking twice is fine. */
    public void object(String token, HttpServletRequest request) {
        String tokenHash = Tokens.hash(token);
        rateLimit.checkPrivacyPageRequest(tokenHash, request);
        inLinksWorkspace(tokenHash, link -> {
            Person person = linksPerson(link);
            contactStop.objectedOnPrivacyPage(person, request);
            return null;
        });
    }

    /**
     * The footer's link and a mail app's one-click Unsubscribe (RFC 8058) both land here; outreach stops the person's
     * runs in this transaction ({@link PersonOptedOut}). Only the first use of a link is recorded, so a mail app
     * posting twice tells nobody twice.
     */
    public void optOut(String token, HttpServletRequest request) {
        String tokenHash = Tokens.hash(token);
        rateLimit.checkPrivacyOptOut(tokenHash, request);
        inLinksWorkspace(tokenHash, link -> {
            Person person = linksPerson(link);
            boolean linkFirstUsed = jdbc.update("""
                    UPDATE app_lm_person_privacy_link SET used_at = :usedAt WHERE id = :id AND used_at IS NULL
                    """, new MapSqlParameterSource("id", link.id())
                    .addValue("usedAt", Timestamp.from(clock.instant()))) > 0;
            contactStop.optedOutByLink(person, link.sentBy(), linkFirstUsed, request);
            return null;
        });
    }

    /**
     * The person's own answer (V280), on a request or a manage link, recorded as a colleague's choice is
     * ({@link ConsentChoiceAnswer}) but proved by the page itself — the words they were shown, their notice version,
     * the time they confirmed — so no note is written. A no is their objection, as the page's own is.
     */
    private void answerChoice(String token, String wireChoice, HttpServletRequest request) {
        ConsentChoice choice = ApiValueEnum.require(ConsentChoice.class, wireChoice, "answer");
        String tokenHash = Tokens.hash(token);
        rateLimit.checkPrivacyPageRequest(tokenHash, request);
        inLinksWorkspace(tokenHash, link -> {
            Person person = liveLinksPerson(link);
            switch (link.purpose()) {
                case CONSENT -> answerRequest(link, person, choice, request);
                case MANAGE -> changeAnswer(link, person, choice, request);
                case NOTICE, OPT_OUT -> throw ApiException.of(ErrorCode.NOT_FOUND);
            }
            return null;
        });
    }

    /**
     * One of the answers the request offered; a yes waits on no objection standing. Letting a renewal end records
     * nothing: it only closes the request, and the consent ends on its date. Answering again while the request is open
     * changes what is still open on it.
     */
    private void answerRequest(PrivacyLink link, Person person, ConsentChoice choice, HttpServletRequest request) {
        List<PersonConsent> asked = consents.askedOnLink(link.id());
        ConsentAsk ask = askOf(link, asked);
        if (ask == null) {
            throw ApiException.of(ErrorCode.NOT_FOUND);
        }
        if (!ask.offers(choice)) {
            throw notOffered();
        }
        if (choice.isYes() && person.getDoNotContactSource() != null) {
            throw ApiException.of(ErrorCode.PERSON_OBJECTION_HELD);
        }
        Instant now = clock.instant();
        if (choice == ConsentChoice.NONE) {
            letRenewalEnd(link, person, asked, now, request);
            return;
        }
        CandidatePrivacySettings firm = settings.settingsOf(link.workspaceId());
        PersonConsent keepOnFile = asked.stream().filter(consent -> consent.purpose() == ConsentPurpose.KEEP_ON_FILE)
                .findFirst().orElseThrow();
        Map<UUID, ShareTarget> positions = shareTargets.each(asked.stream()
                .filter(consent -> consent.purpose() == ConsentPurpose.MANDATE)
                .map(PersonConsent::projectId).collect(Collectors.toSet()));
        List<PersonConsent> held = consents.consentsOf(person.getId());
        List<ConsentChoiceAnswer> answers = new ArrayList<>(ConsentChoiceAnswer.of(choice, held,
                List.copyOf(positions.values()), validUntilOf(keepOnFile, ConsentStatus.GIVEN, firm, now, consents),
                now));
        if (choice == ConsentChoice.THIS_ROLE && keepOnFile.isOpenAt(now)
                && answers.stream().noneMatch(answer -> answer.isFor(keepOnFile))) {
            answers.add(new ConsentChoiceAnswer(ConsentPurpose.KEEP_ON_FILE, null, ConsentStatus.DECLINED, null));
        }
        recordChoice(link, person, ask, choice, held, answers, positions, firm, now, request);
    }

    /**
     * A manage link's change, one of those {@link ChoicesOnPage#managing} offers: narrowing to the roles they are on
     * withdraws keeping them on file, and a no withdraws every yes. Widening is a new consent, asked by a request.
     */
    private void changeAnswer(PrivacyLink link, Person person, ConsentChoice choice, HttpServletRequest request) {
        Instant now = clock.instant();
        List<PersonConsent> held = consents.consentsOf(person.getId());
        List<PersonConsent> live = held.stream().filter(consent -> consent.isLiveAt(now)).toList();
        ChoicesOnPage managed = ChoicesOnPage.managing(live);
        if (!managed.choices().contains(choice)) {
            throw notOffered();
        }
        Map<UUID, ShareTarget> positions = shareTargets.each(live.stream()
                .filter(consent -> consent.purpose() == ConsentPurpose.MANDATE)
                .map(PersonConsent::projectId).collect(Collectors.toSet()));
        List<ConsentChoiceAnswer> answers = ConsentChoiceAnswer.of(choice, held, List.copyOf(positions.values()),
                null, now);
        recordChoice(link, person, managed.ask(), choice, held, answers, positions,
                settings.settingsOf(link.workspaceId()), now, request);
    }

    private static ApiException notOffered() {
        return ApiException.withField(ErrorCode.VALIDATION_FAILED, "choice", "Choose one of the answers offered");
    }

    private void recordChoice(PrivacyLink link, Person person, ConsentAsk ask, ConsentChoice choice,
                              List<PersonConsent> held, List<ConsentChoiceAnswer> answers,
                              Map<UUID, ShareTarget> positions, CandidatePrivacySettings firm, Instant now,
                              HttpServletRequest request) {
        if (choice == ConsentChoice.DECLINED) {
            contactStop.declinedOnPrivacyPage(person, request);
        }
        List<AnsweredConsent> recorded = new ArrayList<>();
        for (ConsentChoiceAnswer answer : answers) {
            PersonConsent consent = held.stream().filter(answer::isFor).findFirst().orElse(null);
            if (consent != null && recordChoiceAnswer(link, person, consent, answer, firm.noticeVersion(), now)) {
                recorded.add(new AnsweredConsent(consent, answer.status(), answer.validUntil(),
                        consent.isLiveAt(now)));
            }
        }
        if (recorded.isEmpty()) {
            return;
        }
        clientView.afterChoice(choice, person.getId(),
                recorded.stream().map(answered -> answered.consent().projectId()).toList());
        UUID aboutProjectId = choice == ConsentChoice.THIS_ROLE && positions.size() == 1
                ? positions.keySet().iterator().next() : null;
        activity.record(person, aboutProjectId, null, PersonActivityKind.CONSENT_ANSWERED,
                PersonActivityDetails.of("choice", choice.value()).and("via", "page"));
        audit.event(ProjectEventType.PERSON_CONSENT_ANSWERED)
                .workspace(link.workspaceId()).target(PERSON_TARGET, person.getId()).from(request)
                .detail("choice", choice.value())
                .detail("ask", ask.value())
                .detailIfPresent("noticeVersion", firm.noticeVersion())
                .record();
        tellTheTeam(link, person, recorded.getFirst().consent().requestedBy());
        // Nobody who just asked not to be contacted is emailed: the page itself says what was recorded.
        if (choice != ConsentChoice.DECLINED) {
            confirm(link, person, recorded, firm, now);
        }
    }

    /**
     * Answered on this request while it is open, in the words it asked; a yes they gave elsewhere is withdrawn in its
     * own words. The event on the link, with those words and their notice version, is the answer's proof.
     */
    private boolean recordChoiceAnswer(PrivacyLink link, Person person, PersonConsent consent,
                                       ConsentChoiceAnswer answer, String noticeVersion, Instant now) {
        boolean onThisRequest = link.id().equals(consent.requestLinkId()) && consent.isOpenAt(now);
        boolean changed = onThisRequest
                ? consents.answer(consent.id(), link.id(), answer.status(), now, answer.validUntil(), noticeVersion)
                : answer.status() == ConsentStatus.WITHDRAWN
                        && consents.withdraw(consent.id(), person.getId(), now, noticeVersion);
        if (!changed) {
            return false;
        }
        consents.appendEvent(link.workspaceId(), person.getId(), consent.id(), ConsentEventAction.ANSWERED,
                answer.status(), ConsentEventVia.PAGE, link.id(), null,
                onThisRequest ? consent.requestWordingVersion() : consent.wordingVersion(),
                onThisRequest ? consent.requestWording() : consent.wording(), now,
                ConsentProof.onTheirPage(noticeVersion));
        return true;
    }

    /** Let it end: nothing is recorded, the consent runs to its own date, and only the renewal request closes. */
    private void letRenewalEnd(PrivacyLink link, Person person, List<PersonConsent> asked, Instant now,
                               HttpServletRequest request) {
        boolean closed = false;
        for (PersonConsent consent : asked) {
            closed |= consents.closeRenewal(consent.id(), link.id(), now);
        }
        if (closed) {
            audit.event(ProjectEventType.PERSON_CONSENT_ANSWERED)
                    .workspace(link.workspaceId()).target(PERSON_TARGET, person.getId()).from(request)
                    .detail("choice", ConsentChoice.NONE.value())
                    .detail("ask", ConsentAsk.RENEWAL.value())
                    .record();
        }
    }

    /**
     * What a request link asks (V280): a renewal, or a request about a position or future roles asked in
     * {@link ConsentWording#VERSION}'s words. Null for any other link, and for an older request per purpose.
     */
    private ConsentAsk askOf(PrivacyLink link, List<PersonConsent> asked) {
        if (link.purpose() != PrivacyLinkPurpose.CONSENT) {
            return null;
        }
        Set<ConsentPurpose> purposes = asked.stream().map(PersonConsent::purpose)
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(ConsentPurpose.class)));
        if (!purposes.contains(ConsentPurpose.KEEP_ON_FILE) || !CHOICE_PURPOSES.containsAll(purposes)) {
            return null;
        }
        if (purposes.size() == 1 && consents.isRenewal(asked.getFirst().id(), link.id())) {
            return ConsentAsk.RENEWAL;
        }
        if (!asked.stream().allMatch(consent -> ConsentWording.VERSION.equals(consent.requestWordingVersion()))) {
            return null;
        }
        return purposes.contains(ConsentPurpose.MANDATE) ? ConsentAsk.POSITION : ConsentAsk.FUTURE_ROLES;
    }

    /**
     * The answer confirmed on this request, read back from what it recorded there; null before one. This role only
     * refuses future roles beside its yes, so a yes is read before a no.
     */
    private static ConsentChoice choiceAnsweredOn(List<PersonConsent> asked, Map<UUID, ConsentStatus> answeredHere) {
        boolean keptOnFile = asked.stream().anyMatch(consent -> consent.purpose() == ConsentPurpose.KEEP_ON_FILE
                && answeredHere.get(consent.id()) == ConsentStatus.GIVEN);
        if (keptOnFile) {
            return ConsentChoice.ALL_ROLES;
        }
        boolean forThisRole = asked.stream().anyMatch(consent -> consent.purpose() == ConsentPurpose.MANDATE
                && answeredHere.get(consent.id()) == ConsentStatus.GIVEN);
        if (forThisRole) {
            return ConsentChoice.THIS_ROLE;
        }
        return answeredHere.values().stream().anyMatch(status -> status == ConsentStatus.DECLINED
                || status == ConsentStatus.WITHDRAWN) ? ConsentChoice.DECLINED : null;
    }

    private ChoicesOnPage choicesOn(PrivacyLink link, List<PersonConsent> shown,
                                    Map<UUID, ConsentStatus> answeredHere) {
        if (link.purpose() == PrivacyLinkPurpose.MANAGE) {
            return ChoicesOnPage.managing(shown);
        }
        ConsentAsk ask = askOf(link, shown);
        return ask == null ? ChoicesOnPage.NONE
                : new ChoicesOnPage(ask, choiceAnsweredOn(shown, answeredHere), ask.choices());
    }

    /** Whoever asked, owns the person or sent the link hears of an answer in the bell. */
    private void tellTheTeam(PrivacyLink link, Person person, UUID asker) {
        List<UUID> recipients = Stream.of(asker, person.getOwnerUserId(), link.sentBy())
                .filter(Objects::nonNull).distinct().toList();
        if (!recipients.isEmpty()) {
            events.publishEvent(new ConsentAnswered(link.workspaceId(), person.getId(), recipients));
        }
    }

    /**
     * An older page's answers (#1267): given or declined on a consent request while it is open, withdrawn on a manage
     * link. Each change is an event, a timeline line and an audit event with no actor; an answer already given is not
     * given twice. Every answer that changed something earns a confirmation, carrying the link to change their mind
     * while anything they agreed to is in force.
     */
    private void answerEach(String token, List<ConsentAnswerRequest> answers, HttpServletRequest request) {
        String tokenHash = Tokens.hash(token);
        rateLimit.checkPrivacyPageRequest(tokenHash, request);
        inLinksWorkspace(tokenHash, link -> {
            Person person = liveLinksPerson(link);
            Instant now = clock.instant();
            Map<UUID, PersonConsent> answerable = switch (link.purpose()) {
                case CONSENT -> consents.askedOnLink(link.id()).stream()
                        .collect(Collectors.toMap(PersonConsent::id, Function.identity()));
                case MANAGE -> consents.consentsOf(person.getId()).stream()
                        .filter(consent -> consent.isLiveAt(now))
                        .collect(Collectors.toMap(PersonConsent::id, Function.identity()));
                case NOTICE, OPT_OUT -> throw ApiException.of(ErrorCode.NOT_FOUND);
            };
            // As the newer page holds it: a yes waits on no objection standing, and no objector is emailed.
            boolean objecting = person.getDoNotContactSource() != null;
            if (objecting && answers.stream()
                    .anyMatch(answer -> answerOf(link.purpose(), answer.answer()) == ConsentStatus.GIVEN)) {
                throw ApiException.of(ErrorCode.PERSON_OBJECTION_HELD);
            }
            CandidatePrivacySettings firm = settings.settingsOf(link.workspaceId());
            List<AnsweredConsent> recorded = new ArrayList<>();
            UUID asker = null;
            for (ConsentAnswerRequest answer : answers) {
                PersonConsent consent = answerable.get(answer.consentId());
                if (consent == null) {
                    throw ApiException.of(ErrorCode.NOT_FOUND);
                }
                ConsentStatus status = answerOf(link.purpose(), answer.answer());
                Instant validUntil = validUntilOf(consent, status, firm, now, consents);
                if (!recordAnswer(link, person, consent, status, validUntil, firm.noticeVersion(), now, request)) {
                    continue;
                }
                asker = asker != null ? asker : consent.requestedBy();
                recorded.add(new AnsweredConsent(consent, status, validUntil, consent.isLiveAt(now)));
            }
            if (recorded.isEmpty()) {
                return null;
            }
            tellTheTeam(link, person, asker);
            if (!objecting) {
                confirm(link, person, recorded, firm, now);
            }
            return null;
        });
    }

    /** A copy or a deletion: told to the admins, answered by a person, never fulfilled from here. */
    public void request(String token, String wireKind, HttpServletRequest request) {
        PrivacyRequestKind kind = ApiValueEnum.require(PrivacyRequestKind.class, wireKind, "request");
        if (kind == PrivacyRequestKind.OBJECTION) {
            throw ApiException.withField(ErrorCode.VALIDATION_FAILED, "kind", "Choose copy or deletion");
        }
        String tokenHash = Tokens.hash(token);
        rateLimit.checkPrivacyPageRequest(tokenHash, request);
        inLinksWorkspace(tokenHash, link -> {
            Person person = linksPerson(link);
            if (askedRecently(person.getId(), kind)) {
                return null;
            }
            activity.record(person, null, null, PersonActivityKind.PRIVACY_REQUEST_RECEIVED,
                    PersonActivityDetails.of("kind", kind.value()));
            privacyRequests.receivedFromPage(link.workspaceId(), person.getId(), kind);
            audit.event(ProjectEventType.PERSON_PRIVACY_REQUESTED)
                    .workspace(link.workspaceId()).target(PERSON_TARGET, person.getId()).from(request)
                    .detail("kind", kind.value())
                    .record();
            events.publishEvent(new PersonPrivacyRequested(link.workspaceId(), person.getId(), kind));
            return null;
        });
    }

    private boolean recordAnswer(PrivacyLink link, Person person, PersonConsent consent, ConsentStatus status,
                                 Instant validUntil, String noticeVersion, Instant now, HttpServletRequest request) {
        boolean renewalDeclined = status == ConsentStatus.DECLINED && consent.isLiveAt(now);
        boolean changed = status == ConsentStatus.WITHDRAWN
                ? consents.withdraw(consent.id(), person.getId(), now, noticeVersion)
                : renewalDeclined ? consents.closeRenewal(consent.id(), link.id(), now)
                : consents.answer(consent.id(), link.id(), status, now, validUntil, noticeVersion);
        if (!changed) {
            return false;
        }
        if (consent.purpose() == ConsentPurpose.SHARE_WITH_CLIENT && consent.projectId() != null) {
            clientView.refreshPosition(consent.projectId());
        }
        boolean answeredRequest = status != ConsentStatus.WITHDRAWN;
        consents.appendEvent(link.workspaceId(), person.getId(), consent.id(), ConsentEventAction.ANSWERED, status,
                ConsentEventVia.PAGE, link.id(), null,
                answeredRequest ? consent.requestWordingVersion() : consent.wordingVersion(),
                answeredRequest ? consent.requestWording() : consent.wording(), now,
                ConsentProof.onTheirPage(noticeVersion));
        activity.record(person, consent.projectId(), null, PersonActivityKind.CONSENT_ANSWERED,
                PersonActivityDetails.of("purpose", consent.purpose().value()).and("status", status.value())
                        .and("via", "page"));
        audit.event(ProjectEventType.PERSON_CONSENT_ANSWERED)
                .workspace(link.workspaceId()).target(PERSON_TARGET, person.getId()).from(request)
                .detail("purpose", consent.purpose().value())
                .detail("status", status.value())
                .record();
        return true;
    }

    /** How long a yes lasts is what the request said when it was sent, never what the settings say today. */
    private static Instant validUntilOf(PersonConsent consent, ConsentStatus status, CandidatePrivacySettings firm,
                                        Instant now, PersonConsentStore consents) {
        if (status == ConsentStatus.GIVEN && consent.purpose() == ConsentPurpose.MANDATE) {
            // Answered after the position closed: it ends twelve months from the close, never open-ended (#1475).
            Instant closedAt = consents.archivedAtOf(consent.projectId());
            return closedAt == null ? null : ConsentClocks.afterPositionCloses(closedAt);
        }
        if (status != ConsentStatus.GIVEN || consent.purpose() != ConsentPurpose.KEEP_ON_FILE) {
            return null;
        }
        int months = promisedMonthsOf(consent, firm);
        if (consent.isLiveAt(now) && consent.validUntil() != null) {
            return PersonConsentService.renewedUntil(consent, months);
        }
        return now.atZone(ZoneOffset.UTC).plusMonths(months).toInstant();
    }

    private static int promisedMonthsOf(PersonConsent consent, CandidatePrivacySettings firm) {
        return consent.requestMonths() != null ? consent.requestMonths() : firm.keepOnFileMonths();
    }

    private static ConsentStatus answerOf(PrivacyLinkPurpose linkPurpose, String wire) {
        ConsentStatus status = ApiValueEnum.require(ConsentStatus.class, wire, "answer");
        boolean allowed = linkPurpose == PrivacyLinkPurpose.MANAGE
                ? status == ConsentStatus.WITHDRAWN
                : status == ConsentStatus.GIVEN || status == ConsentStatus.DECLINED;
        if (!allowed) {
            throw ApiException.withField(ErrorCode.VALIDATION_FAILED, "answer",
                    linkPurpose == PrivacyLinkPurpose.MANAGE ? "Choose withdrawn" : "Choose given or declined");
        }
        return status;
    }

    private void confirm(PrivacyLink link, Person person, List<AnsweredConsent> recorded,
                         CandidatePrivacySettings firm, Instant now) {
        if (person.emailContacts().isEmpty()) {
            return;
        }
        Map<UUID, ShareTarget> targets = shareTargets.each(recorded.stream()
                .map(answered -> answered.consent().projectId()).filter(Objects::nonNull).collect(Collectors.toSet()));
        List<String> lines = recorded.stream().map(answered -> answered.line(targets)).toList();
        confirmations.queue(link.workspaceId(), person, lines, firm, null, now);
    }

    /** What the page lists: a request's own purposes, or a manage link's consents in force. */
    private List<PersonConsent> consentsOn(PrivacyLink link, Person person) {
        Instant now = clock.instant();
        return switch (link.purpose()) {
            case CONSENT -> consents.askedOnLink(link.id());
            case MANAGE -> consents.consentsOf(person.getId()).stream().filter(consent -> consent.isLiveAt(now))
                    .toList();
            case NOTICE, OPT_OUT -> List.of();
        };
    }

    /**
     * Each consent as the page shows it, never a value held. A request shows the words it asked, and what was answered
     * on it, so a reopened link says what the person chose.
     */
    private List<PrivacyPageConsentResponse> consentsShownOn(PrivacyLink link, List<PersonConsent> shown,
                                                             Map<UUID, ConsentStatus> answeredHere,
                                                             CandidatePrivacySettings firm) {
        Instant now = clock.instant();
        boolean request = link.purpose() == PrivacyLinkPurpose.CONSENT;
        Map<UUID, ShareTarget> targets = shareTargets.each(shown.stream().map(PersonConsent::projectId)
                .filter(Objects::nonNull).collect(Collectors.toSet()));
        return shown.stream().map(consent -> {
            boolean open = request && consent.isOpenAt(now) && link.id().equals(consent.requestLinkId());
            ConsentStatus answer = answeredHere.get(consent.id());
            ShareTarget target = consent.projectId() == null ? null : targets.get(consent.projectId());
            return new PrivacyPageConsentResponse(consent.id(), consent.purpose().value(), consent.status().value(),
                    open, request ? consent.requestWording() : consent.wording(), consent.validUntil(),
                    consent.answeredAt(),
                    consent.purpose() == ConsentPurpose.KEEP_ON_FILE ? promisedMonthsOf(consent, firm) : null,
                    answer == null ? null : answer.value(),
                    target == null ? null : target.roleTitle(),
                    target == null ? null : target.clientNamedOrNull(request ? consent.requestClientNamed()
                            : consent.clientNamed()));
        }).toList();
    }

    private <T> T inLinksWorkspace(String tokenHash, Function<PrivacyLink, T> work) {
        ResolvedRow resolved = resolvers.personPrivacyLink(tokenHash)
                .orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND));
        return WorkspaceScope.call(resolved.workspaceId(), () -> transactions.execute(status -> {
            PrivacyLink link = jdbc.query("""
                    SELECT id, workspace_id, person_id, sent_by, expires_at, purpose FROM app_lm_person_privacy_link
                    WHERE id = :id
                    """, new MapSqlParameterSource("id", resolved.id()), (row, index) -> new PrivacyLink(
                    row.getObject("id", UUID.class), row.getObject("workspace_id", UUID.class),
                    row.getObject("person_id", UUID.class), row.getObject("sent_by", UUID.class),
                    row.getTimestamp("expires_at").toInstant(), PrivacyLinkPurpose.valueOf(row.getString("purpose"))))
                    .stream().findFirst().orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND));
            return work.apply(link);
        }));
    }

    /** A consent answer is taken only while its link is open: a request lapses at its date, and a no after it is late. */
    private Person liveLinksPerson(PrivacyLink link) {
        if (link.isExpired(clock.instant())) {
            throw ApiException.of(ErrorCode.PRIVACY_LINK_EXPIRED);
        }
        return linksPerson(link);
    }

    /**
     * Stopping contact and asking for a copy or a deletion are rights, and a right does not lapse with the email that
     * named it: an expired link still takes them, though it no longer shows what is held.
     */
    private Person linksPerson(PrivacyLink link) {
        return people.requireInWorkspace(link.personId(), link.workspaceId());
    }

    private boolean askedRecently(UUID personId, PrivacyRequestKind kind) {
        Boolean asked = jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM app_lm_person_activity
                               WHERE person_id = :personId AND kind = :activityKind AND details ->> 'kind' = :kind
                                 AND occurred_at >= :since)
                """, new MapSqlParameterSource("personId", personId)
                .addValue("activityKind", PersonActivityKind.PRIVACY_REQUEST_RECEIVED.name())
                .addValue("kind", kind.value())
                .addValue("since", Timestamp.from(clock.instant().minus(REPEAT_WINDOW))), Boolean.class);
        return Boolean.TRUE.equals(asked);
    }

    /** The kinds of data held, as fixed tokens; never a value, since the link can be forwarded. */
    private List<String> categoriesOf(Person person) {
        List<String> categories = new ArrayList<>(List.of("name_and_role"));
        if (!person.getProfile().career().isEmpty()) {
            categories.add("career");
        }
        if (person.getLocationCity() != null || person.getLocationCountry() != null) {
            categories.add("location");
        }
        List<CandidateContact> emails = person.emailContacts();
        if (emails.stream().anyMatch(email -> email.getKind() != ContactKind.PERSONAL)) {
            categories.add("work_email");
        }
        if (emails.stream().anyMatch(email -> email.getKind() == ContactKind.PERSONAL)) {
            categories.add("personal_email");
        }
        if (!person.phoneContacts().isEmpty()) {
            categories.add("phone");
        }
        if (person.getLinkedinUrl() != null) {
            categories.add("linkedin");
        }
        CandidateCompensation pay = person.compensation();
        if (pay.baseSalary() != null || pay.bonus() != null || pay.allowances() != null
                || pay.longTermIncentive() != null || pay.noticePeriod() != null
                || !person.expectations().isUnknown()) {
            categories.add("compensation");
        }
        if (person.getLocalNational() != null || person.getNationality() != null || person.getGender() != null
                || person.getYearsExperience() != null) {
            categories.add("background");
        }
        MapSqlParameterSource byPerson = new MapSqlParameterSource("personId", person.getId());
        if (exists("SELECT 1 FROM app_lm_person_note WHERE person_id = :personId", byPerson)) {
            categories.add("notes");
        }
        if (exists("SELECT 1 FROM app_lm_person_document WHERE person_id = :personId", byPerson)) {
            categories.add("documents");
        }
        if (exists("""
                SELECT 1 FROM app_lm_candidate_scorecard s JOIN app_lm_project_candidate c ON c.id = s.candidate_id
                WHERE c.person_id = :personId""", byPerson)) {
            categories.add("assessments");
        }
        return categories;
    }

    private boolean exists(String query, MapSqlParameterSource parameters) {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS (" + query + ")", parameters, Boolean.class));
    }

    /** {@code wasLive}: in force when answered, so a no only closed its renewal and it runs to its own date. */
    private record AnsweredConsent(PersonConsent consent, ConsentStatus status, Instant validUntil, boolean wasLive) {

        String line(Map<UUID, ShareTarget> targets) {
            ShareTarget target = consent.projectId() == null ? null : targets.get(consent.projectId());
            String label = ConsentWording.labelOf(consent.purpose(),
                    target == null ? null : target.clientNamedOrNull(status == ConsentStatus.WITHDRAWN
                            ? consent.clientNamed() : consent.requestClientNamed()),
                    target == null ? null : target.roleTitle());
            return label + ": " + switch (status) {
                case GIVEN -> validUntil == null ? "Yes" : "Yes, until " + ConsentWording.dayOf(validUntil);
                case DECLINED -> wasLive && consent.validUntil() != null
                        ? "Not renewed, ends on " + ConsentWording.dayOf(consent.validUntil())
                        : "No";
                default -> "Withdrawn";
            };
        }
    }

    /**
     * What a page offers (V280): a request's answers and the one given on it, or a manage link's answer in force and
     * the answers it may change to.
     */
    private record ChoicesOnPage(ConsentAsk ask, ConsentChoice choice, List<ConsentChoice> choices) {

        static final ChoicesOnPage NONE = new ChoicesOnPage(null, null, List.of());

        /**
         * A yes to every role narrows to the roles they are on, or becomes a no; a yes to named roles becomes a no. A
         * consent in force from an older request per purpose alone offers none, and is withdrawn one by one.
         */
        static ChoicesOnPage managing(List<PersonConsent> live) {
            boolean keptOnFile = live.stream().anyMatch(consent -> consent.purpose() == ConsentPurpose.KEEP_ON_FILE);
            boolean onPositions = live.stream().anyMatch(consent -> consent.purpose() == ConsentPurpose.MANDATE);
            if (keptOnFile) {
                return new ChoicesOnPage(onPositions ? ConsentAsk.POSITION : ConsentAsk.FUTURE_ROLES,
                        ConsentChoice.ALL_ROLES, onPositions
                                ? List.of(ConsentChoice.THIS_ROLE, ConsentChoice.DECLINED)
                                : List.of(ConsentChoice.DECLINED));
            }
            return onPositions
                    ? new ChoicesOnPage(ConsentAsk.POSITION, ConsentChoice.THIS_ROLE, List.of(ConsentChoice.DECLINED))
                    : NONE;
        }
    }

    private record PrivacyLink(UUID id, UUID workspaceId, UUID personId, UUID sentBy, Instant expiresAt,
                               PrivacyLinkPurpose purpose) {

        boolean isExpired(Instant now) {
            return !now.isBefore(expiresAt);
        }
    }
}
