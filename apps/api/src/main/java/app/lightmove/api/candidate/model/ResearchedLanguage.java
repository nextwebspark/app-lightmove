package app.lightmove.api.candidate.model;

import org.springframework.modulith.NamedInterface;

/** A language with the proficiency the profile states, where it states one. */
@NamedInterface(name = "api", propagate = false)
public record ResearchedLanguage(String name, String proficiency) {}
