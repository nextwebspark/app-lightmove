package app.lightmove.api.candidate.service;

import app.lightmove.api.candidate.constant.PersonActivityKind;
import app.lightmove.api.candidate.constant.PrivacyNoticeChannel;
import app.lightmove.api.candidate.model.CandidatePrivacySettings;
import app.lightmove.api.candidate.model.MintedStopLink;
import app.lightmove.api.candidate.model.OutreachPrivacyFooter;
import app.lightmove.api.candidate.model.Person;
import app.lightmove.api.candidate.repository.PersonRepository;
import app.lightmove.api.core.audit.constant.ProjectEventType;
import app.lightmove.api.core.audit.service.AuditService;
import app.lightmove.api.core.config.DataProtectionSettings;
import app.lightmove.api.core.config.LightMoveProperties;
import app.lightmove.api.core.email.service.EmailTemplates;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.modulith.NamedInterface;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The privacy footer every outreach email ends with, behind {@code DATA_PROTECTION_ENABLED}: the firm, where the
 * person's details came from, its notice, and a link to stop emails. Each email gets a stop link of its own, minted in
 * the transaction that prepares the send, which is also the {@code List-Unsubscribe} header's one-click target.
 */
@Service
@RequiredArgsConstructor
@NamedInterface(name = "api", propagate = false)
public class OutreachPrivacyService {

    private static final String PERSON_TARGET = "person";

    private final LightMoveProperties properties;
    private final CandidateStopLinks stopLinks;
    private final EmailTemplates templates;
    private final PersonRepository people;
    private final CandidatePrivacySettingsService settings;
    private final PersonActivityRecorder activity;
    private final AuditService audit;
    private final UncavaNoticeRecords uncavaNotice;
    private final DataRequestNames names;

    public boolean isOffered() {
        DataProtectionSettings dataProtection = properties.dataProtection();
        return dataProtection != null && dataProtection.enabled();
    }

    /** Null when data protection is off: the email goes without a footer. */
    @Transactional(propagation = Propagation.MANDATORY)
    public OutreachPrivacyFooter footerFor(UUID workspaceId, UUID personId, UUID senderUserId, Instant now) {
        if (!isOffered() || personId == null) {
            return null;
        }
        Person person = people.requireInWorkspace(personId, workspaceId);
        CandidatePrivacySettings firm = settings.settingsOf(workspaceId);
        MintedStopLink minted = stopLinks.mint(workspaceId, personId, senderUserId, now);
        String notice = firm.noticeUrl() == null ? minted.privacyPageUrl() : firm.noticeUrl();
        String candidateNoticeUrl = properties.legal().candidateNoticeUrl();
        String html = templates.buildOutreachPrivacyFooterHtml(statementOf(person, firmNameOf(workspaceId, firm)), notice,
                minted.stop().pageUrl(), candidateNoticeUrl);
        return new OutreachPrivacyFooter(html, minted.stop().oneClickUrl(), firm.isReadyForNotices(),
                properties.legal().linksCandidateNotice());
    }

    /**
     * The footer's sentence for each person, as the composer and Add to sequence preview it; empty when data
     * protection is off.
     */
    @Transactional(readOnly = true)
    public Map<UUID, String> footerStatementsOf(UUID workspaceId, Collection<UUID> personIds) {
        if (!isOffered() || personIds.isEmpty()) {
            return Map.of();
        }
        String firmName = firmNameOf(workspaceId, settings.settingsOf(workspaceId));
        return people.findByWorkspaceIdAndIdIn(workspaceId, personIds).stream()
                .collect(Collectors.toMap(Person::getId, person -> statementOf(person, firmName)));
    }

    /**
     * An outreach email went with this footer. Carrying the firm's privacy details, it told a person never told before,
     * which is recorded as their notice (someone already told keeps the telling they had); linking Uncava's own notice,
     * that version is now theirs (#1490).
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordFooterDelivered(UUID workspaceId, UUID personId, UUID senderUserId, OutreachPrivacyFooter footer,
                                      Instant sentAt) {
        if (footer == null || personId == null) {
            return;
        }
        if (footer.givesNotice()) {
            recordToldByOutreach(workspaceId, personId, senderUserId, sentAt);
        }
        if (footer.linksUncavaNotice()) {
            uncavaNotice.recordDelivered(workspaceId, List.of(personId), sentAt);
        }
    }

    private void recordToldByOutreach(UUID workspaceId, UUID personId, UUID senderUserId, Instant sentAt) {
        Person person = people.findByIdAndWorkspaceId(personId, workspaceId).orElse(null);
        if (person == null || person.getPrivacyNotifiedAt() != null) {
            return;
        }
        person.recordNotified(sentAt, PrivacyNoticeChannel.OUTREACH_EMAIL,
                settings.settingsOf(workspaceId).noticeVersion());
        activity.record(person, null, senderUserId, PersonActivityKind.PRIVACY_NOTICE_SENT,
                PersonActivityDetails.of("channel", PrivacyNoticeChannel.OUTREACH_EMAIL));
        audit.event(ProjectEventType.PERSON_PRIVACY_NOTICE_SENT)
                .actor(senderUserId).workspace(workspaceId).target(PERSON_TARGET, personId)
                .detail("channel", PrivacyNoticeChannel.OUTREACH_EMAIL.value())
                .record();
    }

    /** An admin may clear the legal name; the email still names the firm, by its workspace. */
    private String firmNameOf(UUID workspaceId, CandidatePrivacySettings firm) {
        return firm.controllerName() == null ? names.workspaceNameOf(workspaceId) : firm.controllerName();
    }

    private static String statementOf(Person person, String firmName) {
        return firmName + " holds your professional details, which came from "
                + PrivacyNoticeWording.sourceOf(person.getSource()) + ".";
    }
}
