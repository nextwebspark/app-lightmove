package app.lightmove.api.triagecompany.dto;

import java.util.List;
import java.util.UUID;

/** Exactly who moved with the company: what its Undo sends back. */
public record CompanyStageMovedResponse(UUID triageCompanyId, String from, List<UUID> executiveIds) {}
