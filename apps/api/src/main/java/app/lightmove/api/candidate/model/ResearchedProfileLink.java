package app.lightmove.api.candidate.model;

import org.springframework.modulith.NamedInterface;

/** A link a research vendor named on a profile — GitHub, X, a personal site. */
@NamedInterface(name = "api", propagate = false)
public record ResearchedProfileLink(String label, String url) {}
