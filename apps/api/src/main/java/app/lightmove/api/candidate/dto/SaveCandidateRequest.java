package app.lightmove.api.candidate.dto;

import app.lightmove.api.candidate.model.CandidateProfile;
import app.lightmove.api.candidate.model.PersonNote;
import app.lightmove.api.core.email.service.EmailAddressNormaliser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import tools.jackson.databind.annotation.JsonDeserialize;

/**
 * An executive as the Add and Edit drawer submits them; create and full replace share the payload. Only the name is
 * required. Given a {@code triageCompanyId} (the mandate's company row, not an Apollo id), the server snapshots its
 * name and ignores {@code employerName}.
 */
public record SaveCandidateRequest(
        UUID triageCompanyId,

        @NotBlank(message = "A name is required")
        @Size(max = 200, message = "A name must be 200 characters or fewer")
        String fullName,

        @Size(max = 200)
        String title,

        /** A {@code Seniority} wire token — "Board", "N-1", … Omitted means not established. */
        @Size(max = 16)
        String seniority,

        /** A status key of the workspace's pipeline. Omitted files them at its starting status. */
        @Size(max = 40)
        String status,

        /** Ignored when {@code triageCompanyId} names one of the mandate's companies. */
        @Size(max = 200)
        String employerName,

        /** One address, as the plugin's capture and a spreadsheet cell supply it. Joins the ledger. */
        @JsonDeserialize(converter = EmailAddressNormaliser.class)
        @Email(message = "That doesn't look like a valid email")
        @Size(max = 320)
        String email,

        /** One number, likewise. */
        @Size(max = 50)
        String phone,

        /** Every address, as the Add form supplies them — each with the kind the person gave it. */
        @Size(max = 10, message = "Ten email addresses is the most a profile holds")
        List<@Valid ContactEntryDto> emails,

        @Size(max = 10, message = "Ten phone numbers is the most a profile holds")
        List<@Valid ContactEntryDto> phones,

        @Size(max = 500)
        String linkedinUrl,

        @Size(max = 100)
        String locationCountry,

        @Size(max = 100)
        String locationCity,

        @Size(max = 100)
        String nationality,

        /** A {@code Gender} wire token. Omitted means nobody recorded it, which is not "other". */
        @Size(max = 16)
        String gender,

        @PositiveOrZero(message = "Years of experience cannot be negative")
        @Max(value = 70, message = "That figure looks like a typo")
        Integer yearsExperience,

        @Size(max = 4000)
        String summary,

        /** Not stored on the row: filed as a general note on the person, about this mandate (V96). */
        @Size(max = PersonNote.MAX_BODY)
        String note,

        @Valid
        CandidateCompensationDto compensation,

        @Size(max = CandidateProfile.MOST_CAREER_POSTS, message = "A career history holds {max} posts at most")
        List<@Valid CandidateCareerEntryDto> career,

        @Size(max = CandidateProfile.MOST_LANGUAGES, message = "{max} languages is more than anyone speaks")
        List<@Size(max = CandidateProfile.LONGEST_LANGUAGE) String> languages,

        /** A {@code CandidateSource} wire token. Omitted means typed in by hand. */
        @Size(max = 32)
        String source,

        /** Where the plugin read the profile. Ignored for a profile typed in by hand. */
        @Size(max = 1000)
        String sourceUrl,

        /**
         * Values for this mandate's custom columns, keyed by each column's {@code fieldKey}.
         * CustomColumnService.applyTo states what a row may store.
         */
        Map<String, String> customFields,

        /** True from the drawer's Background save: the reader has reviewed its AI-proposed values. */
        Boolean confirmBackground,

        /**
         * The possible-duplicate dialog's "add a different person": file a new person even though the
         * workspace holds someone of that name at that employer. Read on a hand-typed add only.
         */
        Boolean addAsNewPerson,

        /**
         * The same dialog's "add them here": file this workspace person rather than whoever the keys
         * would find. Read on a hand-typed add only.
         */
        UUID existingPersonId,

        /**
         * True from the Add form when its LinkedIn lookup found this profile: the save files that research, or, when the
         * server no longer holds it, researches the profile in the background as a capture does. Read on a hand-typed add.
         */
        Boolean lookedUpProfile,

        /** Why they left, where {@code status} is a way out that offers reasons; read on an add and a status move. */
        UUID exitReasonId,

        @Size(max = 500, message = "Keep the note to 500 characters")
        String exitNote
) {

    /** An executive found by a people search: who and where they are, everything else left to research. */
    public static SaveCandidateRequest ofFoundExecutive(UUID triageCompanyId, String fullName, String title,
                                                        String linkedinUrl, String locationCountry,
                                                        String locationCity) {
        return new SaveCandidateRequest(triageCompanyId, fullName, title, null, null, null, null, null, null, null,
                linkedinUrl, locationCountry, locationCity, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null);
    }

    /**
     * An executive an integration adds: who and where they are, at the mandate's company named, at a status of the
     * pipeline or its first. Nothing the screens reserve to a person's review (notes, contacts, the package, a
     * possible-duplicate choice) is accepted from outside.
     */
    public static SaveCandidateRequest ofIntegration(UUID triageCompanyId, String fullName, String title,
                                                     String status, String linkedinUrl, String locationCountry,
                                                     String locationCity) {
        return new SaveCandidateRequest(triageCompanyId, fullName, title, null, status, null, null, null, null, null,
                linkedinUrl, locationCountry, locationCity, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null);
    }

    /** The same write, landing at the company the server resolved for it. */
    public SaveCandidateRequest withTriageCompanyId(UUID resolvedTriageCompanyId) {
        return new SaveCandidateRequest(resolvedTriageCompanyId, fullName, title, seniority, status, employerName,
                email, phone, emails, phones, linkedinUrl, locationCountry, locationCity, nationality, gender,
                yearsExperience, summary, note, compensation, career, languages, source, sourceUrl, customFields,
                confirmBackground, addAsNewPerson, existingPersonId, lookedUpProfile, exitReasonId, exitNote);
    }
}
