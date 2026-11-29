package app.lightmove.api.enrichment.candidate.model;

import app.lightmove.api.candidate.constant.BackgroundField;
import app.lightmove.api.candidate.model.CandidateCareerEntry;
import app.lightmove.api.candidate.model.CandidateDossier;
import app.lightmove.api.candidate.model.CandidateEducationEntry;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;
import java.util.Set;

/**
 * An eval case's profile — the shape {@code eval/golden-row.schema.json} documents. It carries only what
 * {@link CandidateDossier} allows, so a case can never put a contact, a salary or a note in front of the model.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record GoldenProfile(String fullName, String title, String companyName, String locationCity,
                            String locationCountry, String summary, List<CandidateCareerEntry> career,
                            List<CandidateEducationEntry> education, List<String> skills, List<String> languages) {

    public CandidateDossier dossierMissing(Set<BackgroundField> missing) {
        return new CandidateDossier(fullName, title, companyName, locationCity, locationCountry, null, summary,
                orEmpty(career), orEmpty(education), orEmpty(skills), orEmpty(languages), missing);
    }

    private static <T> List<T> orEmpty(List<T> values) {
        return values == null ? List.of() : values;
    }
}
