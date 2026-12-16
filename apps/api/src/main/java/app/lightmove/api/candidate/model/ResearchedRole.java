package app.lightmove.api.candidate.model;

import org.springframework.modulith.NamedInterface;

/** A career post as research described it, with the text the person wrote about it — the career itself stays on the profile. */
@NamedInterface(name = "api", propagate = false)
public record ResearchedRole(String company, String title, String period, String location, String description) {}
