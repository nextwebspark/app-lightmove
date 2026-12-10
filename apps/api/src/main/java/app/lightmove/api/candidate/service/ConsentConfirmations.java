package app.lightmove.api.candidate.service;

import app.lightmove.api.candidate.constant.PrivacyLinkPurpose;
import app.lightmove.api.candidate.model.CandidatePrivacySettings;
import app.lightmove.api.candidate.model.ConsentConfirmationQueued;
import app.lightmove.api.candidate.model.MintedPrivacyLink;
import app.lightmove.api.candidate.model.Person;
import app.lightmove.api.candidate.model.PersonConsent;
import app.lightmove.api.candidate.model.PrivacyLinkUrls;
import app.lightmove.api.core.config.LightMoveProperties;
import app.lightmove.api.core.email.service.EmailTemplates;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

/**
 * The email confirming what a person answered, sent once the answer commits. While anything they agreed to is in force
 * it carries a manage link lasting as long as the longest of it; a consent with no end date counts as
 * {@link #MANAGE_LINK_MONTHS} from now, so withdrawing stays as easy as agreeing (Art. 7(3)).
 */
@Component
class ConsentConfirmations {

    private static final int MANAGE_LINK_MONTHS = 36;

    private final PersonConsentStore consents;
    private final PrivacyLinkStore privacyLinks;
    private final CandidateStopLinks stopLinks;
    private final EmailTemplates templates;
    private final ApplicationEventPublisher events;
    private final PrivacyLinkUrls linkUrls;

    ConsentConfirmations(PersonConsentStore consents, PrivacyLinkStore privacyLinks, CandidateStopLinks stopLinks,
                         EmailTemplates templates, ApplicationEventPublisher events, LightMoveProperties properties) {
        this.consents = consents;
        this.privacyLinks = privacyLinks;
        this.stopLinks = stopLinks;
        this.templates = templates;
        this.events = events;
        this.linkUrls = new PrivacyLinkUrls(properties.web().baseUrl());
    }

    /**
     * One line per answer, already worded; nothing is queued for someone with no email address. {@code sentBy} is the
     * colleague who recorded the answer, null for the person's own.
     */
    void queue(UUID workspaceId, Person person, List<String> lines, CandidatePrivacySettings firm, UUID sentBy,
               Instant now) {
        if (person.emailContacts().isEmpty()) {
            return;
        }
        List<PersonConsent> live = consents.consentsOf(person.getId()).stream()
                .filter(consent -> consent.isLiveAt(now)).toList();
        String manageLink = null;
        String manageUntil = null;
        if (!live.isEmpty()) {
            Instant undatedUntil = now.atZone(ZoneOffset.UTC).plusMonths(MANAGE_LINK_MONTHS).toInstant();
            Instant lastsUntil = live.stream()
                    .map(consent -> consent.validUntil() != null ? consent.validUntil() : undatedUntil)
                    .max(Instant::compareTo).orElseThrow();
            MintedPrivacyLink manage = privacyLinks.mint(workspaceId, person.getId(), PrivacyLinkPurpose.MANAGE, null,
                    now, Duration.between(now, lastsUntil));
            manageLink = linkUrls.pageOf(manage.token());
            manageUntil = ConsentWording.dayOf(lastsUntil);
        }
        events.publishEvent(new ConsentConfirmationQueued(workspaceId, person.getId(),
                templates.buildConsentConfirmationEmail(person.emailContacts().getFirst().getValue(),
                        person.getFullName(), firm.controllerName(), firm.privacyContactEmail(),
                        ConsentWording.dayOf(now), lines, manageLink, manageUntil, firm.noticeUrl(),
                        stopLinks.mint(workspaceId, person.getId(), sentBy, now).stop())));
    }
}
