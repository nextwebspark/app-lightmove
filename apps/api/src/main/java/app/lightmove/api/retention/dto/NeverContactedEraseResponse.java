package app.lightmove.api.retention.dto;

/** What one batch did, and how many the rule still reaches. */
public record NeverContactedEraseResponse(int erased, int sendInFlight, long remaining) {}
