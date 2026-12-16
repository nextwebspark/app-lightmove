package app.lightmove.api.candidate.model;

import org.springframework.modulith.NamedInterface;

/** One certification, publication, project, award, membership, course, patent, recommendation or post, in whichever terms it came. */
@NamedInterface(name = "api", propagate = false)
public record ResearchedProfileItem(String title, String subtitle, String period, String url, String description) {}
