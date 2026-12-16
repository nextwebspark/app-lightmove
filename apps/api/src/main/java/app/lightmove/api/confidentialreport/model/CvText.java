package app.lightmove.api.confidentialreport.model;

import java.util.UUID;

/** The CV a report reads, as the model sees it: its text with email addresses and phone numbers taken out. */
public record CvText(UUID versionId, String fileName, String text) {}
