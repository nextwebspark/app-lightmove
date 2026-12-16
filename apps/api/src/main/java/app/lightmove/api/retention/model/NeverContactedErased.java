package app.lightmove.api.retention.model;

/** What one Delete of the never-contacted did; {@code sendInFlight}, an email to them still going out, so kept. */
public record NeverContactedErased(int erased, int sendInFlight) {}
