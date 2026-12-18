package app.lightmove.api.candidate.model;

import app.lightmove.api.candidate.constant.Gender;
import app.lightmove.api.candidate.constant.LocalNational;
import org.springframework.modulith.NamedInterface;

/**
 * What a report may count about one executive: only values a person recorded or confirmed, each null otherwise.
 * {@code nationality} is citizenship, an ISO 3166-1 alpha-2 code.
 */
@NamedInterface(name = "api", propagate = false)
public record PersonDemographics(LocalNational localNational, String nationality, Gender gender) {

    public static final PersonDemographics NONE = new PersonDemographics(null, null, null);
}
