package app.lightmove.api.publicapi.dto;

import app.lightmove.api.candidate.constant.BackgroundField;
import app.lightmove.api.candidate.dto.CandidateResponse;
import app.lightmove.api.candidate.model.PersonDemographics;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.UnaryOperator;

/**
 * An executive as a key reads them. A seniority or years of experience a model proposed and no researcher has
 * since confirmed is sent as null: outside the product there is no badge to say it is a guess. Local-national
 * status, nationality and gender are only ever a person's record (#1468), and leave only under their own scope.
 */
@Schema(name = "Candidate", description = "An executive a position has mapped. Seniority, local-national status, "
        + "nationality, gender and years of experience are null until a person has recorded or confirmed them; "
        + "local-national status, nationality and gender are also null unless the key holds "
        + "candidates.demographics:read")
public record PublicCandidate(
        @Schema(description = "This executive's id within the position") UUID id,
        @Schema(description = "The person's id, the same on every position that maps them, so one person can be followed across positions")
        UUID personId,
        @Schema(description = "The position's company they are mapped at; null where their employer is not in its universe",
                nullable = true)
        UUID companyId,
        @Schema(description = "Their employer's name", nullable = true, example = "ACWA Power") String companyName,
        @Schema(description = "Their full name", example = "Layla Haddad") String fullName,
        @Schema(description = "Their current title", nullable = true, example = "Chief Financial Officer") String title,
        @Schema(description = "Their level against the role", nullable = true,
                allowableValues = {"Board", "C-Suite", "N-1", "N-2", "N-3"}, example = "C-Suite")
        String seniority,
        @Schema(description = "Where they stand on this position: a status key of the workspace's pipeline. The "
                + "built-in keys identified, contacted, engaged, interested, notInterested, offLimits and outOfScope "
                + "are always present; a workspace may add its own",
                example = "contacted")
        String status,
        @Schema(description = "The status's name as the workspace spells it", example = "Contacted")
        String statusLabel,
        @Schema(description = "Whether the status is a way out of the process: whoever holds one is no longer "
                + "pursued on this position, whatever stage it sits under", example = "false")
        boolean outOfProcess,
        @Schema(description = "The pipeline stage the status sits under") PublicPipelineStage pipelineStage,
        @Schema(description = "Their LinkedIn profile", nullable = true,
                example = "https://www.linkedin.com/in/layla-haddad") String linkedinUrl,
        @Schema(description = "The city they live in", nullable = true, example = "Dubai") String city,
        @Schema(description = "The country they live in", nullable = true, example = "United Arab Emirates")
        String country,
        @Schema(description = "Whether they count towards a Gulf localisation quota, as the team confirmed it; null "
                + "where not confirmed. Null unless the key holds candidates.demographics:read", nullable = true,
                allowableValues = {"uae_national", "ksa_national", "other_gcc_national", "not_local_national"})
        String localNational,
        @Schema(description = "Their citizenship, an ISO 3166-1 alpha-2 country code. Null unless the key holds "
                + "candidates.demographics:read", nullable = true, example = "AE")
        String nationality,
        @Schema(description = "Their gender, where recorded. Null unless the key holds candidates.demographics:read",
                nullable = true,
                allowableValues = {"female", "male", "other"})
        String gender,
        @Schema(description = "Years of experience", nullable = true, example = "18") Integer yearsExperience,
        @Schema(description = "A short profile summary", nullable = true) String summary,
        @Schema(description = "Their career, latest first") List<PublicCareerEntry> career,
        @Schema(description = "Their education") List<PublicEducationEntry> education,
        @Schema(description = "Languages they speak", example = "[\"Arabic\", \"English\"]") List<String> languages,
        @Schema(description = "Skills from their profile") List<String> skills,
        @Schema(description = "When the position mapped them") Instant addedAt,
        @Schema(description = "Every email and phone known for them. Null unless the key holds candidates.contacts:read",
                nullable = true)
        PublicContacts contacts,
        @Schema(description = "Their current package. Null unless the key holds candidates.compensation:read",
                nullable = true)
        PublicCompensation compensation
) {

    /** {@code demographics} is null for a reader without {@code candidates.demographics:read}. */
    public static PublicCandidate of(CandidateResponse candidate, boolean withContacts, boolean withCompensation,
                                     PersonDemographics demographics) {
        Set<String> proposed = candidate.aiInferredFields() == null ? Set.of() : candidate.aiInferredFields();
        return new PublicCandidate(candidate.id(), candidate.personId(), candidate.triageCompanyId(),
                candidate.companyName(), candidate.fullName(), candidate.title(),
                recorded(proposed, BackgroundField.SENIORITY, candidate.seniority()),
                candidate.status(), candidate.statusLabel(), candidate.statusOutOfProcess(),
                PublicPipelineStage.of(candidate.pipelineStage()),
                candidate.linkedinUrl(), candidate.locationCity(), candidate.locationCountry(),
                demographics == null || demographics.localNational() == null ? null
                        : demographics.localNational().value(),
                demographics == null ? null : demographics.nationality(),
                demographics == null || demographics.gender() == null ? null : demographics.gender().value(),
                recorded(proposed, BackgroundField.YEARS_EXPERIENCE, candidate.yearsExperience()),
                candidate.summary(),
                candidate.career().stream()
                        .map(entry -> new PublicCareerEntry(entry.company(), entry.title(), entry.period(),
                                entry.location()))
                        .toList(),
                candidate.education().stream()
                        .map(school -> new PublicEducationEntry(school.school(), school.degree(), school.period()))
                        .toList(),
                candidate.languages(), candidate.skills(), candidate.addedAt(),
                withContacts ? PublicContacts.of(candidate.contacts()) : null,
                withCompensation ? PublicCompensation.of(candidate.compensation()) : null);
    }

    /** This executive with their free text rewritten — summary as prose, titles as lines — and every other field kept. */
    public PublicCandidate withFreeText(UnaryOperator<String> prose, UnaryOperator<String> line) {
        return new PublicCandidate(id, personId, companyId, companyName, fullName, line.apply(title), seniority, status,
                statusLabel, outOfProcess, pipelineStage, linkedinUrl, city, country, localNational, nationality, gender,
                yearsExperience, prose.apply(summary),
                career.stream()
                        .map(entry -> new PublicCareerEntry(entry.company(), line.apply(entry.title()), entry.period(),
                                entry.location()))
                        .toList(),
                education, languages, skills, addedAt, contacts, compensation);
    }

    private static <T> T recorded(Set<String> proposed, BackgroundField field, T value) {
        return proposed.contains(field.key()) ? null : value;
    }
}
