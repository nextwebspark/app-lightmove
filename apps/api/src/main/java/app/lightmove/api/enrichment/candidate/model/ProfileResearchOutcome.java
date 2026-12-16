package app.lightmove.api.enrichment.candidate.model;

import app.lightmove.api.candidate.model.EnrichedProfile;
import app.lightmove.api.core.error.model.ApiException;

/** How one profile's research came out: held already, bought now, absent, not offered, or refused before any read. */
public sealed interface ProfileResearchOutcome {

    record OnFile(EnrichedProfile research) implements ProfileResearchOutcome {}

    record Fetched(EnrichedProfile research) implements ProfileResearchOutcome {}

    record NotFound() implements ProfileResearchOutcome {}

    record Unavailable() implements ProfileResearchOutcome {}

    /**
     * The research named a profile the suppression list holds, for an address the list did not: the same human, so
     * nothing of it is held. {@code paidRead} when the vendor was asked for it.
     */
    record NamesSuppressedProfile(boolean paidRead) implements ProfileResearchOutcome {}

    /** Suppressed or restricted: researching them again would itself be processing. */
    record Refused(ApiException reason) implements ProfileResearchOutcome {}
}
