package app.lightmove.api.triagecompany.dto;

import java.util.List;
import java.util.UUID;

/** Where a company stood and exactly who moved with it, so an Undo puts back what the move took. */
public record CompanyStageMovedResponse(UUID triageCompanyId, String from, List<UUID> executiveIds) {}
