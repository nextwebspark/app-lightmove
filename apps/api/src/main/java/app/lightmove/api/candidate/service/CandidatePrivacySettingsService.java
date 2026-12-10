package app.lightmove.api.candidate.service;

import app.lightmove.api.candidate.constant.CandidatePrivacyMode;
import app.lightmove.api.candidate.constant.LawfulBasis;
import app.lightmove.api.candidate.constant.PrivacyJurisdiction;
import app.lightmove.api.candidate.dto.CandidatePrivacySettingsResponse;
import app.lightmove.api.candidate.dto.PrivacyNoticeVersionResponse;
import app.lightmove.api.candidate.dto.PrivacyNoticeVersionsResponse;
import app.lightmove.api.candidate.dto.PublishPrivacyNoticeVersionRequest;
import app.lightmove.api.candidate.dto.UpdateCandidatePrivacySettingsRequest;
import app.lightmove.api.candidate.model.CandidatePrivacySettings;
import app.lightmove.api.candidate.model.PrivacyLinkUrls;
import app.lightmove.api.common.constant.ApiValueEnum;
import app.lightmove.api.core.audit.constant.WorkspaceEventType;
import app.lightmove.api.core.audit.service.AuditService;
import app.lightmove.api.core.config.LightMoveProperties;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.net.URISyntaxException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The firm's own privacy details (#923), one row per workspace. Read by every notice and by the drawer; changed by an
 * admin, audited by the names of the fields that changed and never their values. Since V280 one switch, tracking
 * consent, replaces the mode; {@code privacy_mode} is still written beside it until the next release drops it.
 */
@Service
@RequiredArgsConstructor
public class CandidatePrivacySettingsService {

    private static final Set<Integer> KEEP_ON_FILE_MONTHS = Set.of(12, 24, 36);
    /** Renewal is asked a fixed 30 days before a keep-on-file consent ends (V280); the card no longer offers it. */
    static final int RENEWAL_DAYS_BEFORE = 30;

    private final NamedParameterJdbcTemplate jdbc;
    private final AuditService audit;
    private final JurisdictionPolicy jurisdictions;
    private final LightMoveProperties properties;

    /**
     * The settings in force, in one read. A jurisdiction the deployment holds in consent mode (B13) reads as tracking
     * consent whatever the row says, so a change to {@code consent-mode-jurisdictions} moves every workspace at once.
     * Once a notice version is published, the link is that version's (#1474): a version always means one text. With
     * neither its own link nor a version, the firm's notice is Uncava's standard one (V285).
     */
    @Transactional(readOnly = true)
    public CandidatePrivacySettings settingsOf(UUID workspaceId) {
        return jdbc.query("""
                SELECT s.workspace_id IS NOT NULL AS held, s.controller_name, s.privacy_contact_email, s.notice_url,
                       s.default_lawful_basis, s.track_consent, s.consent_keep_on_file, s.keep_on_file_months,
                       s.consent_share_with_client, s.consent_marketing, s.consent_renewal_days, s.jurisdiction,
                       v.version AS notice_version, v.notice_url AS version_url, ws.privacy_notice_key
                FROM (SELECT CAST(:workspaceId AS uuid) AS workspace_id) w
                LEFT JOIN app_lm_workspace ws ON ws.id = w.workspace_id
                LEFT JOIN app_lm_workspace_candidate_privacy s ON s.workspace_id = w.workspace_id
                LEFT JOIN LATERAL (
                    SELECT version, notice_url FROM app_lm_workspace_privacy_notice_version
                    WHERE workspace_id = w.workspace_id ORDER BY published_at DESC, id DESC LIMIT 1) v ON true
                """, new MapSqlParameterSource("workspaceId", workspaceId), (row, index) -> {
                    String noticeVersion = row.getString("notice_version");
                    String key = row.getString("privacy_notice_key");
                    String standardNoticeUrl = key == null ? null
                            : new PrivacyLinkUrls(properties.web().baseUrl()).standardNoticeOf(key);
                    if (!row.getBoolean("held")) {
                        return CandidatePrivacySettings.notSetUp(standardNoticeUrl, noticeVersion);
                    }
                    PrivacyJurisdiction jurisdiction = row.getString("jurisdiction") == null ? null
                            : PrivacyJurisdiction.valueOf(row.getString("jurisdiction"));
                    String noticeUrl = noticeVersion != null ? row.getString("version_url") : row.getString("notice_url");
                    return new CandidatePrivacySettings(row.getString("controller_name"),
                            row.getString("privacy_contact_email"), noticeUrl, standardNoticeUrl,
                            LawfulBasis.valueOf(row.getString("default_lawful_basis")),
                            row.getBoolean("track_consent") || jurisdictions.requiresConsent(jurisdiction),
                            row.getBoolean("consent_keep_on_file"), row.getInt("keep_on_file_months"),
                            row.getBoolean("consent_share_with_client"), row.getBoolean("consent_marketing"),
                            row.getInt("consent_renewal_days"), jurisdiction, noticeVersion);
                })
                .getFirst();
    }

    /** Where the firm is regulated (#1479), alone: null until chosen. */
    @Transactional(readOnly = true)
    public PrivacyJurisdiction jurisdictionOf(UUID workspaceId) {
        return jdbc.query("SELECT jurisdiction FROM app_lm_workspace_candidate_privacy WHERE workspace_id = :workspaceId",
                        new MapSqlParameterSource("workspaceId", workspaceId),
                        (row, index) -> row.getString("jurisdiction"))
                .stream().filter(Objects::nonNull).map(PrivacyJurisdiction::valueOf).findFirst().orElse(null);
    }

    @Transactional(readOnly = true)
    public CandidatePrivacySettingsResponse responseOf(UUID workspaceId) {
        return toResponse(settingsOf(workspaceId));
    }

    @Transactional
    public CandidatePrivacySettingsResponse change(UUID actorId, UUID workspaceId,
                                                   UpdateCandidatePrivacySettingsRequest request,
                                                   HttpServletRequest httpRequest) {
        CandidatePrivacySettings held = settingsOf(workspaceId);
        PrivacyJurisdiction jurisdiction = request.jurisdiction() == null ? held.jurisdiction()
                : ApiValueEnum.require(PrivacyJurisdiction.class, request.jurisdiction(), "jurisdiction");
        boolean consentRequired = jurisdictions.requiresConsent(jurisdiction);
        CandidatePrivacySettings wanted = new CandidatePrivacySettings(blankToNull(request.controllerName()),
                blankToNull(request.privacyContactEmail()), noticeUrlOf(request.noticeUrl()), held.standardNoticeUrl(),
                ApiValueEnum.require(LawfulBasis.class, request.defaultLawfulBasis(), "lawful basis"),
                trackConsentOf(request, held),
                orHeld(request.keepOnFile(), held.keepOnFile()),
                keepOnFileMonthsOf(request.keepOnFileMonths(), held.keepOnFileMonths()),
                orHeld(request.shareWithClient(), held.shareWithClient()),
                orHeld(request.marketing(), held.marketing()),
                RENEWAL_DAYS_BEFORE, jurisdiction, held.publishedNoticeVersion());
        // A jurisdiction that requires consent (B13) keeps tracking on with or without the firm's details: nobody is
        // asked anything until they are saved, since readyForConsent needs them. The default basis stays the firm's own.
        if (consentRequired && !wanted.trackConsent()) {
            throw ApiException.of(ErrorCode.CONSENT_MODE_REQUIRED);
        }
        if (!consentRequired && wanted.trackConsent() && !wanted.isReadyForNotices()) {
            throw ApiException.of(ErrorCode.CANDIDATE_PRIVACY_NOT_SET_UP);
        }
        // Once a version is published its link is the notice (#1474); a new link is a new version, never an edit.
        if (held.publishedNoticeVersion() != null && !Objects.equals(held.ownNoticeUrl(), wanted.ownNoticeUrl())) {
            throw ApiException.withField(ErrorCode.PRIVACY_NOTICE_LINK_VERSIONED, "noticeUrl",
                    "Publish a new version of your notice to change its link");
        }
        List<String> changed = changedFields(held, wanted);
        if (changed.isEmpty()) {
            return toResponse(held);
        }
        jdbc.update("""
                INSERT INTO app_lm_workspace_candidate_privacy
                    (workspace_id, controller_name, privacy_contact_email, notice_url, default_lawful_basis, privacy_mode,
                     track_consent, consent_keep_on_file, keep_on_file_months, consent_share_with_client,
                     consent_marketing, consent_renewal_days, jurisdiction, updated_by)
                VALUES (:workspaceId, :controllerName, :contact, :noticeUrl, :basis, :mode, :trackConsent, :keepOnFile,
                        :keepOnFileMonths, :shareWithClient, :marketing, :renewalDays, :jurisdiction, :actorId)
                ON CONFLICT (workspace_id) DO UPDATE SET
                    controller_name = EXCLUDED.controller_name,
                    privacy_contact_email = EXCLUDED.privacy_contact_email,
                    notice_url = EXCLUDED.notice_url,
                    default_lawful_basis = EXCLUDED.default_lawful_basis,
                    privacy_mode = EXCLUDED.privacy_mode,
                    track_consent = EXCLUDED.track_consent,
                    consent_keep_on_file = EXCLUDED.consent_keep_on_file,
                    keep_on_file_months = EXCLUDED.keep_on_file_months,
                    consent_share_with_client = EXCLUDED.consent_share_with_client,
                    consent_marketing = EXCLUDED.consent_marketing,
                    consent_renewal_days = EXCLUDED.consent_renewal_days,
                    jurisdiction = EXCLUDED.jurisdiction,
                    updated_by = EXCLUDED.updated_by
                """, new MapSqlParameterSource("workspaceId", workspaceId)
                .addValue("controllerName", wanted.controllerName())
                .addValue("contact", wanted.privacyContactEmail())
                .addValue("noticeUrl", wanted.ownNoticeUrl())
                .addValue("basis", wanted.defaultLawfulBasis().name())
                .addValue("mode", wanted.mode().name())
                .addValue("trackConsent", wanted.trackConsent())
                .addValue("keepOnFile", wanted.keepOnFile())
                .addValue("keepOnFileMonths", wanted.keepOnFileMonths())
                .addValue("shareWithClient", wanted.shareWithClient())
                .addValue("marketing", wanted.marketing())
                .addValue("renewalDays", wanted.renewalDaysBefore())
                .addValue("jurisdiction", wanted.jurisdiction() == null ? null : wanted.jurisdiction().name())
                .addValue("actorId", actorId));
        audit.event(WorkspaceEventType.WORKSPACE_UPDATED)
                .actor(actorId).workspace(workspaceId).from(httpRequest)
                .detail("section", "candidatePrivacy")
                .detail("changed", String.join(",", changed))
                .record();
        return toResponse(wanted);
    }

    /** Every version of the firm's notice published, newest first, and who was last told under an older one. */
    @Transactional(readOnly = true)
    public PrivacyNoticeVersionsResponse noticeVersionsOf(UUID workspaceId) {
        MapSqlParameterSource parameters = new MapSqlParameterSource("workspaceId", workspaceId);
        List<PrivacyNoticeVersionResponse> versions = new ArrayList<>(jdbc.query("""
                SELECT v.version, v.notice_url, v.published_at, u.full_name AS published_by_name
                FROM app_lm_workspace_privacy_notice_version v
                LEFT JOIN app_lm_user u ON u.id = v.published_by
                WHERE v.workspace_id = :workspaceId
                ORDER BY v.published_at DESC, v.id DESC
                """, parameters, (row, index) -> new PrivacyNoticeVersionResponse(row.getString("version"),
                row.getString("notice_url"), row.getTimestamp("published_at").toInstant(),
                row.getString("published_by_name"), index == 0)));
        // Anyone told before the first version was published was told under none, which is older too.
        long older = versions.isEmpty() ? 0 : jdbc.queryForObject("""
                SELECT count(*) FROM app_lm_person
                WHERE workspace_id = :workspaceId AND privacy_notified_at IS NOT NULL
                  AND privacy_notice_version IS DISTINCT FROM :current
                """, parameters.addValue("current", versions.getFirst().version()), Long.class);
        return new PrivacyNoticeVersionsResponse(List.copyOf(versions), older);
    }

    /**
     * A new version of the firm's notice (#1474): every telling and answer from now on records it, and its link becomes
     * the one every notice and footer sends people to. A name is never used twice, so a version always means one text.
     */
    @Transactional
    public PrivacyNoticeVersionsResponse publishNoticeVersion(UUID actorId, UUID workspaceId,
                                                              PublishPrivacyNoticeVersionRequest request,
                                                              HttpServletRequest httpRequest) {
        String version = request.version().strip();
        String noticeUrl = noticeUrlOf(request.noticeUrl());
        MapSqlParameterSource parameters = new MapSqlParameterSource("workspaceId", workspaceId)
                .addValue("version", version)
                .addValue("noticeUrl", noticeUrl)
                .addValue("actorId", actorId);
        int added = jdbc.update("""
                INSERT INTO app_lm_workspace_privacy_notice_version (workspace_id, version, notice_url, published_by)
                VALUES (:workspaceId, :version, :noticeUrl, :actorId)
                ON CONFLICT (workspace_id, version) DO NOTHING
                """, parameters);
        if (added == 0) {
            throw ApiException.withField(ErrorCode.PRIVACY_NOTICE_VERSION_TAKEN, "version",
                    "That version was published before");
        }
        jdbc.update("""
                INSERT INTO app_lm_workspace_candidate_privacy (workspace_id, notice_url, updated_by)
                VALUES (:workspaceId, :noticeUrl, :actorId)
                ON CONFLICT (workspace_id) DO UPDATE SET notice_url = EXCLUDED.notice_url, updated_by = EXCLUDED.updated_by
                """, parameters);
        audit.event(WorkspaceEventType.WORKSPACE_UPDATED)
                .actor(actorId).workspace(workspaceId).from(httpRequest)
                .detail("section", "candidatePrivacy")
                .detail("changed", "noticeVersion")
                .detail("noticeVersion", version)
                .record();
        return noticeVersionsOf(workspaceId);
    }

    private static List<String> changedFields(CandidatePrivacySettings held, CandidatePrivacySettings wanted) {
        List<String> changed = new ArrayList<>();
        if (!Objects.equals(held.controllerName(), wanted.controllerName())) {
            changed.add("controllerName");
        }
        if (!Objects.equals(held.privacyContactEmail(), wanted.privacyContactEmail())) {
            changed.add("privacyContactEmail");
        }
        if (!Objects.equals(held.ownNoticeUrl(), wanted.ownNoticeUrl())) {
            changed.add("noticeUrl");
        }
        if (held.defaultLawfulBasis() != wanted.defaultLawfulBasis()) {
            changed.add("defaultLawfulBasis");
        }
        if (held.trackConsent() != wanted.trackConsent()) {
            changed.add("trackConsent");
        }
        if (held.keepOnFile() != wanted.keepOnFile()) {
            changed.add("keepOnFile");
        }
        if (held.keepOnFileMonths() != wanted.keepOnFileMonths()) {
            changed.add("keepOnFileMonths");
        }
        if (held.shareWithClient() != wanted.shareWithClient()) {
            changed.add("shareWithClient");
        }
        if (held.marketing() != wanted.marketing()) {
            changed.add("marketing");
        }
        if (held.renewalDaysBefore() != wanted.renewalDaysBefore()) {
            changed.add("renewalDaysBefore");
        }
        if (held.jurisdiction() != wanted.jurisdiction()) {
            changed.add("jurisdiction");
        }
        return changed;
    }

    /** An absolute https link with a host: every notice and footer sends people to it. */
    private static String noticeUrlOf(String raw) {
        String url = blankToNull(raw);
        if (url == null) {
            return null;
        }
        if (!isHttpsLinkWithHost(url)) {
            throw ApiException.withField(ErrorCode.VALIDATION_FAILED, "noticeUrl", "Enter a link starting with https://");
        }
        return url;
    }

    private static boolean isHttpsLinkWithHost(String url) {
        try {
            URI uri = new URI(url);
            return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null && uri.getHost().contains(".");
        } catch (URISyntaxException invalid) {
            return false;
        }
    }

    private static boolean orHeld(Boolean asked, boolean held) {
        return asked == null ? held : asked;
    }

    private static int keepOnFileMonthsOf(Integer asked, int held) {
        if (asked == null) {
            return held;
        }
        if (!KEEP_ON_FILE_MONTHS.contains(asked)) {
            throw ApiException.withField(ErrorCode.VALIDATION_FAILED, "keepOnFileMonths", "Choose 12, 24 or 36 months");
        }
        return asked;
    }

    /** The switch where sent, else an older client's mode, else what is held. */
    private static boolean trackConsentOf(UpdateCandidatePrivacySettingsRequest request,
                                          CandidatePrivacySettings held) {
        if (request.trackConsent() != null) {
            return request.trackConsent();
        }
        if (request.privacyMode() != null) {
            return ApiValueEnum.require(CandidatePrivacyMode.class, request.privacyMode(), "privacy mode")
                    == CandidatePrivacyMode.CONSENT;
        }
        return held.trackConsent();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private CandidatePrivacySettingsResponse toResponse(CandidatePrivacySettings settings) {
        return new CandidatePrivacySettingsResponse(settings.controllerName(), settings.privacyContactEmail(),
                settings.ownNoticeUrl(), settings.defaultLawfulBasis().value(), settings.isReadyForNotices(),
                settings.mode().value(), settings.keepOnFile(), settings.keepOnFileMonths(),
                settings.shareWithClient(), settings.marketing(), settings.renewalDaysBefore(),
                settings.isReadyForConsent(),
                settings.jurisdiction() == null ? null : settings.jurisdiction().value(),
                jurisdictions.requiresConsent(settings.jurisdiction()), jurisdictions.consentRequiredTokens(),
                settings.publishedNoticeVersion(), settings.trackConsent(), settings.usesStandardNotice(),
                settings.standardNoticeUrl());
    }

    /** When the firm last changed its candidate privacy, which the standard notice reads as its own last change. */
    @Transactional(readOnly = true)
    public Optional<Instant> lastChangedAt(UUID workspaceId) {
        return jdbc.query("SELECT updated_at FROM app_lm_workspace_candidate_privacy WHERE workspace_id = :workspaceId",
                        new MapSqlParameterSource("workspaceId", workspaceId),
                        (row, index) -> row.getTimestamp("updated_at").toInstant())
                .stream().findFirst();
    }
}
