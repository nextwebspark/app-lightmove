package app.lightmove.api.publicapi.service;

import app.lightmove.api.publicapi.constant.HandoffAction;
import app.lightmove.api.triagecompany.constant.TriageCompanyStatus;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * The SPA's address for each {@link HandoffAction}: {@code apps/web/src/app/routes.tsx}, and the drawer's
 * {@code ?candidate=…&section=…} companions, are what these must open.
 */
public record HandoffUrls(String baseUrl) {

    public String url(HandoffAction action, UUID projectId, @Nullable UUID candidateId, @Nullable UUID companyId,
                      @Nullable TriageCompanyStatus stage) {
        String position = baseUrl + "/projects/" + projectId;
        return switch (action) {
            case OPEN_POSITION -> position;
            case OPEN_EXECUTIVE, REMOVE_EXECUTIVE -> executive(position, candidateId, null);
            case SEND_EMAIL -> executive(position, candidateId, "outreach");
            case BOOK_MEETING -> executive(position, candidateId, "meetings");
            case FIND_CONTACT -> executive(position, candidateId, "contact");
            case OPEN_COMPANY -> position + "/companies/" + slugOf(stage) + "?company=" + companyId;
            case ENROL_IN_SEQUENCE -> position + "/outreach/sequences";
            case IMPORT_SPREADSHEET -> position + "/companies/universe?import=1";
        };
    }

    private static String executive(String position, @Nullable UUID candidateId, @Nullable String section) {
        String drawer = position + "/pipeline?candidate=" + candidateId;
        return section == null ? drawer : drawer + "&section=" + section;
    }

    /** The SPA's stage slugs ({@code triageStages.ts}). */
    private static String slugOf(@Nullable TriageCompanyStatus stage) {
        return stage == null ? "universe" : switch (stage) {
            case IN_UNIVERSE -> "universe";
            case SHORTLISTED -> "shortlisted";
            case DECLINED -> "declined";
        };
    }
}
