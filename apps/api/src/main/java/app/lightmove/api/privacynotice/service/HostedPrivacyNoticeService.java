package app.lightmove.api.privacynotice.service;

import app.lightmove.api.candidate.constant.StandardNoticeEdition;
import app.lightmove.api.candidate.model.CandidatePrivacySettings;
import app.lightmove.api.candidate.service.CandidatePrivacySettingsService;
import app.lightmove.api.core.config.LightMoveProperties;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.ratelimit.service.RateLimitGuard;
import app.lightmove.api.core.tenant.WorkspaceScope;
import app.lightmove.api.privacynotice.dto.HostedPrivacyNoticeResponse;
import app.lightmove.api.retention.service.CandidateRetentionService;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Uncava's standard privacy notice in one firm's name (V285). The key is found on {@code app_lm_workspace}, which
 * carries no row-level security, and everything else is read inside that workspace's scope. A firm that has since
 * linked its own notice answers with no facts, only that link, so an old email's footer still lands somewhere true.
 */
@Service
@RequiredArgsConstructor
public class HostedPrivacyNoticeService {

    private static final Pattern NOTICE_KEY = Pattern.compile("[0-9a-f]{32}");

    private final NamedParameterJdbcTemplate jdbc;
    private final CandidatePrivacySettingsService privacy;
    private final CandidateRetentionService retention;
    private final RateLimitGuard rateLimits;
    private final LightMoveProperties properties;

    public HostedPrivacyNoticeResponse open(String key, HttpServletRequest request) {
        if (key == null || !NOTICE_KEY.matcher(key).matches()) {
            throw ApiException.of(ErrorCode.NOT_FOUND);
        }
        rateLimits.checkStandardNoticeOpen(key, request);
        FirmOfNotice firm = jdbc.query("""
                SELECT id, name, mode FROM app_lm_workspace WHERE privacy_notice_key = :key AND status <> 'DELETED'
                """, new MapSqlParameterSource("key", key), (row, index) -> new FirmOfNotice(
                row.getObject("id", UUID.class), row.getString("name"), "AGENCY".equals(row.getString("mode"))))
                .stream().findFirst()
                .orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND));
        return WorkspaceScope.call(firm.workspaceId(), () -> noticeOf(firm));
    }

    private HostedPrivacyNoticeResponse noticeOf(FirmOfNotice firm) {
        CandidatePrivacySettings settings = privacy.settingsOf(firm.workspaceId());
        String firmName = settings.controllerName() != null ? settings.controllerName() : firm.name();
        String uncavaNoticeUrl = properties.legal().candidateNoticeUrl();
        if (!settings.usesStandardNotice()) {
            return HostedPrivacyNoticeResponse.replacedBy(firmName, settings.noticeUrl(), uncavaNoticeUrl);
        }
        return new HostedPrivacyNoticeResponse(firmName, settings.privacyContactEmail(), firm.agency(),
                settings.jurisdiction() == null ? null : settings.jurisdiction().value(),
                settings.defaultLawfulBasis().value(), settings.trackConsent(), settings.keepOnFile(),
                settings.keepOnFileMonths(), settings.shareWithClient(), settings.marketing(),
                retention.period(firm.workspaceId()).months(), StandardNoticeEdition.CURRENT,
                updatedOn(firm.workspaceId()), uncavaNoticeUrl, null);
    }

    /** The edition's date, or a later change to anything the notice is written from. */
    private LocalDate updatedOn(UUID workspaceId) {
        LocalDate changed = Stream.of(privacy.lastChangedAt(workspaceId), retention.periodChangedAt(workspaceId))
                .flatMap(Optional::stream)
                .max(Instant::compareTo)
                .map(at -> LocalDate.ofInstant(at, ZoneOffset.UTC))
                .orElse(StandardNoticeEdition.PUBLISHED_ON);
        return changed.isAfter(StandardNoticeEdition.PUBLISHED_ON) ? changed : StandardNoticeEdition.PUBLISHED_ON;
    }

    private record FirmOfNotice(UUID workspaceId, String name, boolean agency) {}
}
