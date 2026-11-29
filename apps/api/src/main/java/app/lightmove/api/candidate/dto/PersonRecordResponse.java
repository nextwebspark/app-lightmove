package app.lightmove.api.candidate.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * A workspace person outside any one mandate, as the Candidates drawer reads them: the profile every
 * position shares, how to reach them, where they are mapped, and the team's own facts about them —
 * owner, tags, do not contact, a restriction of processing. Staff-only; a client seat reaches none of it.
 */
public record PersonRecordResponse(
        UUID personId,
        String fullName,
        String title,
        String companyName,
        /** The employer's logo, as the Candidates list draws it; null for none. */
        String companyLogoUrl,
        /** A {@code Seniority} wire token. */
        String seniority,
        String linkedinUrl,
        /** When research last landed, ISO-8601; null for someone never researched, who has no photo. */
        String enrichedAt,
        String locationCity,
        String locationCountry,
        /** A {@code LocalNational} wire token; null is "not confirmed". The pool is staff-only, so its drawer reads it. */
        String localNational,
        /** Citizenship, an ISO 3166-1 alpha-2 code. */
        String nationality,
        /** A {@code Gender} wire token. */
        String gender,
        Integer yearsExperience,
        String summary,
        CandidateCompensationDto compensation,
        List<CandidateCareerEntryDto> career,
        CandidateContactsDto contacts,
        List<PersonPositionResponse> positions,
        UUID ownerUserId,
        /** Null unless the person is marked do not contact. */
        DoNotContactResponse doNotContact,
        /** Null unless processing of the person is restricted. */
        ProcessingRestrictionResponse processingRestriction,
        /** The lawful basis in force and whether, and how, the person was told (#923). */
        PersonPrivacyResponse privacy,
        List<UUID> tagIds,
        /** A {@code CandidateSource} wire token: the door the person first came through. */
        String source,
        Instant addedAt,
        UUID addedByUserId,
        String addedByName,
        /** What research vendors said beyond the profile (V229), laid together; null for someone never researched. */
        PersonResearchDetailsDto research,
        /** When a research vendor itself last read the profile; null where none said. */
        Instant researchSeenAt
) {}
