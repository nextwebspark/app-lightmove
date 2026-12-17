package app.lightmove.api.triagecompany.dto;

/** {@code skipped} were already gone, or never this mandate's. */
public record TriageBulkRemoveResponse(int removed, long executivesRemoved, int skipped) {}
