package app.lightmove.api.candidate.model;

import app.lightmove.api.common.constant.Seniority;

/** What the background call read off a researched profile — either may be null. */
public record InferredBackground(Integer yearsExperience, Seniority seniority) {

    public static final InferredBackground NONE = new InferredBackground(null, null);
}
