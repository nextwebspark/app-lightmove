package app.lightmove.api.workspace.dto;

import app.lightmove.api.common.persona.model.HiringPersona;
import app.lightmove.api.workspace.constant.CalendarSync;
import app.lightmove.api.workspace.constant.WorkspaceMode;
import java.time.Instant;
import java.util.UUID;

/** Settings → General. */
public record WorkspaceResponse(
        UUID id,
        String name,
        String slug,
        String logoMark,
        String emailDomain,
        WorkspaceMode mode,
        CalendarSync calendarSync,
        WorkspaceAiControlsResponse aiControls,
        String defaultRegion,
        String defaultCurrency,
        String plan,
        long memberCount,
        Instant createdAt,
        HiringPersona persona,
        WorkspaceCompanyResponse company,
        WorkspaceDateTimeResponse dateTime,
        /** The workspace's language code, English when it has none or has one no longer shown. */
        String language,
        /** How long a deleted workspace is kept before everything goes, for the Delete workspace copy. */
        long deletionGraceDays,
        /** How many days back a teammate's approach warns before outreach; 0 is off. */
        int recentlyApproachedDays
) {}
