package app.lightmove.api.candidate.service;

import app.lightmove.api.candidate.constant.CandidatePrivacyMode;
import app.lightmove.api.candidate.constant.LawfulBasis;
import app.lightmove.api.candidate.dto.CandidatePrivacySettingsResponse;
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
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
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
 * consent, replaces the mode; {@code privacy_mode} is still written beside it until the next release drops it. Since
 * V286 the default basis is always legitimate interests, and a new own link records its notice version itself.
 */
@Service
@RequiredArgsConstructor
public class CandidatePrivacySettingsService {

    private static final Set<Integer> KEEP_ON_FILE_MONTHS = Set.of(12, 24, 36);
    /** Renewal is asked a fixed 30 days before a keep-on-file consent ends (V280); the card no longer offers it. */
    static final int RENEWAL_DAYS_BEFORE = 30;

    private final NamedParameterJdbcTemplate jdbc;
    private final AuditService audit;
    private final LightMoveProperties properties;
    private final Clock clock;

    /**
     * The settings in force, in one read. The firm's own link is its notice, recorded under the version saved with it
     * (#1474); without one, the firm's notice is Uncava's standard one (V285).
     */
    @Transactional(readOnly = true)
    public CandidatePrivacySettings settingsOf(UUID workspaceId) {
        return jdbc.query("""
                SELECT s.workspace_id IS NOT NULL AS held, s.controller_name, s.privacy_contact_email, s.notice_url,
                       s.default_lawful_basis, s.track_consent, s.consent_keep_on_file, s.keep_on_file_months,
                       s.consent_share_with_client, s.consent_marketing, s.consent_renewal_days, s.updated_at,
                       v.version AS notice_version, v.notice_url AS version_url, ws.privacy_notice_key
                FROM (SELECT CAST(:workspaceId AS uuid) AS workspace_id) w
                LEFT JOIN app_lm_workspace ws ON ws.id = w.workspace_id
                LEFT JOIN app_lm_workspace_candidate_privacy s ON s.workspace_id = w.workspace_id
                LEFT JOIN LATERAL (
                    SELECT version, notice_url FROM app_lm_workspace_privacy_notice_version
                    WHERE workspace_id = w.workspace_id ORDER BY published_at DESC, id DESC LIMIT 1) v ON true
                """, new MapSqlParameterSource("workspaceId", workspaceId), (row, index) -> {
                    String key = row.getString("privacy_notice_key");
                    String standardNoticeUrl = key == null || !properties.dataProtection().standardNotice() ? null
                            : new PrivacyLinkUrls(properties.web().baseUrl()).standardNoticeOf(key);
                    if (!row.getBoolean("held")) {
                        return CandidatePrivacySettings.notSetUp(standardNoticeUrl);
                    }
                    String noticeUrl = row.getString("notice_url");
                    String noticeVersion = noticeUrl != null && noticeUrl.equals(row.getString("version_url"))
                            ? row.getString("notice_version") : null;
                    return new CandidatePrivacySettings(row.getString("controller_name"),
                            row.getString("privacy_contact_email"), noticeUrl, standardNoticeUrl,
                            LawfulBasis.valueOf(row.getString("default_lawful_basis")), row.getBoolean("track_consent"),
                            row.getBoolean("consent_keep_on_file"), row.getInt("keep_on_file_months"),
                            row.getBoolean("consent_share_with_client"), row.getBoolean("consent_marketing"),
                            row.getInt("consent_renewal_days"), noticeVersion,
                            row.getTimestamp("updated_at").toInstant());
                })
                .getFirst();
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
        CandidatePrivacySettings wanted = new CandidatePrivacySettings(blankToNull(request.controllerName()),
                blankToNull(request.privacyContactEmail()), noticeUrlOf(request.noticeUrl()), held.standardNoticeUrl(),
                LawfulBasis.LEGITIMATE_INTEREST,
                trackConsentOf(request, held),
                orHeld(request.keepOnFile(), held.keepOnFile()),
                keepOnFileMonthsOf(request.keepOnFileMonths(), held.keepOnFileMonths()),
                orHeld(request.shareWithClient(), held.shareWithClient()),
                orHeld(request.marketing(), held.marketing()),
                RENEWAL_DAYS_BEFORE, held.publishedNoticeVersion(), held.changedAt());
        if (wanted.trackConsent() && !wanted.isReadyForNotices()) {
            throw ApiException.of(ErrorCode.CANDIDATE_PRIVACY_NOT_SET_UP);
        }
        List<String> changed = changedFields(held, wanted);
        if (changed.isEmpty()) {
            return toResponse(held);
        }
        jdbc.update("""
                INSERT INTO app_lm_workspace_candidate_privacy
                    (workspace_id, controller_name, privacy_contact_email, notice_url, default_lawful_basis, privacy_mode,
                     track_consent, consent_keep_on_file, keep_on_file_months, consent_share_with_client,
                     consent_marketing, consent_renewal_days, updated_by)
                VALUES (:workspaceId, :controllerName, :contact, :noticeUrl, :basis, :mode, :trackConsent, :keepOnFile,
                        :keepOnFileMonths, :shareWithClient, :marketing, :renewalDays, :actorId)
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
                .addValue("actorId", actorId));
        String noticeVersion = wanted.ownNoticeUrl() != null && changed.contains("noticeUrl")
                ? recordNoticeVersion(actorId, workspaceId, wanted.ownNoticeUrl()) : null;
        audit.event(WorkspaceEventType.WORKSPACE_UPDATED)
                .actor(actorId).workspace(workspaceId).from(httpRequest)
                .detail("section", "candidatePrivacy")
                .detail("changed", String.join(",", changed))
                .detailIfPresent("noticeVersion", noticeVersion)
                .record();
        return toResponse(settingsOf(workspaceId));
    }

    /**
     * A new own link is a new version of the firm's notice (#1474), named by the day it was saved, so every telling from
     * now on records which text it pointed to. A name is never used twice: a second change that day is "-2".
     */
    private String recordNoticeVersion(UUID actorId, UUID workspaceId, String noticeUrl) {
        String day = LocalDate.now(clock.withZone(ZoneOffset.UTC)).toString();
        MapSqlParameterSource parameters = new MapSqlParameterSource("workspaceId", workspaceId)
                .addValue("noticeUrl", noticeUrl)
                .addValue("actorId", actorId);
        for (int attempt = 1; ; attempt++) {
            String version = attempt == 1 ? day : day + "-" + attempt;
            int added = jdbc.update("""
                    INSERT INTO app_lm_workspace_privacy_notice_version (workspace_id, version, notice_url, published_by)
                    VALUES (:workspaceId, :version, :noticeUrl, :actorId)
                    ON CONFLICT (workspace_id, version) DO NOTHING
                    """, parameters.addValue("version", version));
            if (added > 0) {
                return version;
            }
        }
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
                settings.isReadyForConsent(), settings.publishedNoticeVersion(), settings.trackConsent(),
                settings.usesStandardNotice(), settings.standardNoticeUrl());
    }
}
