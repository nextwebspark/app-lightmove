package app.lightmove.api.candidate.model;

/** A privacy email's words ready to send, every variable filled (#1477); {@code custom} says they are the firm's own. */
public record FilledPrivacyEmail(String subject, String body, boolean custom) {}
