package app.lightmove.api.candidate.dto;

/**
 * The letter confirming an erasure to the person, as a page to save and as text to paste into a reply. Built from what
 * the erasure read before it deleted, and never stored: this response is its only copy.
 */
public record PersonErasureConfirmationResponse(String fileName, String html, String text) {}
