package app.lightmove.api.candidate.model;

import app.lightmove.api.common.constant.Seniority;
import org.springframework.modulith.NamedInterface;

/** What the background call read off a researched profile — either may be null. */
@NamedInterface(name = "api", propagate = false)
public record InferredBackground(Integer yearsExperience, Seniority seniority) {

    public static final InferredBackground NONE = new InferredBackground(null, null);
}
