package app.lightmove.api.enrichment.contact.dto;

import jakarta.validation.constraints.NotNull;

/** Settings → Data & retention → Contact lookup: the admin's switch (#1480). */
public record UpdateContactLookupRequest(@NotNull Boolean enabled) {}
