package app.lightmove.api.triagecompany.dto;

import java.util.List;

/** {@code skipped} were already at the stage, already gone, or never this mandate's. */
public record TriageBulkMoveResponse(List<CompanyStageMovedResponse> moved, int skipped) {}
