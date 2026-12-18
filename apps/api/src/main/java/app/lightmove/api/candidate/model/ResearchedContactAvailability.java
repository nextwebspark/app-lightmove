package app.lightmove.api.candidate.model;

import org.springframework.modulith.NamedInterface;

/** Whether a vendor holds each kind of contact — flags only; revealing one is a separate, paid call. */
@NamedInterface(name = "api", propagate = false)
public record ResearchedContactAvailability(boolean personalEmail, boolean workEmail, boolean phone) {}
