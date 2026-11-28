package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.confidentialreport.model.CvEmployer;
import app.lightmove.api.confidentialreport.model.CvEmployerRole;
import app.lightmove.api.confidentialreport.model.CvFacts;
import app.lightmove.api.confidentialreport.model.CvLanguage;
import app.lightmove.api.confidentialreport.model.CvRole;
import app.lightmove.api.confidentialreport.model.CvStudy;
import app.lightmove.api.core.llm.model.BlockedAnswer;
import app.lightmove.api.core.llm.service.StructuredPrompt;
import app.lightmove.api.core.llm.service.StructuredPromptFactory;
import java.util.List;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * One model call lifting a CV's facts for a report — its current role, languages, career, education and training — and
 * code that keeps only what is in the CV word for word: an item whose snippet is not there goes, and so does any
 * achievement or remit that was reworded. Nothing is inferred about the person.
 */
@Slf4j
@Service
public class CvFactsReader {

    static final String PROMPT_ID = "confidential-report-cv-facts";

    private static final String BLOCKED = "{\"employers\":[{\"name\":\"" + BlockedAnswer.MARKER + "\"}]}";

    static final String USER_MESSAGE = """
            THE CV (email addresses and phone numbers removed)
            {cv}
            """;

    private final StructuredPrompt prompt;

    public CvFactsReader(StructuredPromptFactory prompts) {
        this.prompt = prompts.create(PROMPT_ID, BLOCKED);
    }

    /**
     * Throws when the model cannot be reached, which fails the draft as worth another try; a CV the guard stopped, or
     * one the model found nothing in, reads as no facts and the record fills in.
     */
    CvFacts read(String cv) {
        ModelAnswer answered = prompt.ask(ModelAnswer.class, user -> user.text(USER_MESSAGE).param("cv", cv));
        if (answered == null) {
            return CvFacts.NONE;
        }
        if (answered.employers() != null && answered.employers().stream()
                .anyMatch(employer -> employer != null && BlockedAnswer.matches(employer.name()))) {
            log.info("The CV facts read was stopped by the guard; the record fills the career");
            return CvFacts.NONE;
        }
        VerbatimText source = new VerbatimText(cv);
        return new CvFacts(currentRoleOf(answered.currentRole(), source), languagesOf(answered.languages(), source),
                employersOf(answered.employers(), source), studiesOf(answered.education(), source),
                studiesOf(answered.training(), source));
    }

    private static CvRole currentRoleOf(ModelRole role, VerbatimText source) {
        if (role == null || !present(role.title()) || !source.contains(role.snippet())) {
            return null;
        }
        return new CvRole(role.title().strip(), copied(role.company(), source), role.snippet().strip());
    }

    private static List<CvLanguage> languagesOf(List<ModelLanguage> languages, VerbatimText source) {
        return nonNull(languages).stream()
                .filter(language -> present(language.language()) && source.contains(language.snippet()))
                .map(language -> new CvLanguage(language.language().strip(), copied(language.level(), source),
                        language.snippet().strip()))
                .toList();
    }

    private static List<CvEmployer> employersOf(List<ModelEmployer> employers, VerbatimText source) {
        return nonNull(employers).stream()
                .filter(employer -> present(employer.name()) && source.contains(employer.name()))
                .map(employer -> new CvEmployer(employer.name().strip(), nonNull(employer.roles()).stream()
                        .filter(role -> present(role.title()) && source.contains(role.snippet()))
                        .map(role -> new CvEmployerRole(role.title().strip(), copied(role.dates(), source),
                                copied(role.remit(), source), nonNull(role.achievements()).stream()
                                .filter(source::contains).map(String::strip).limit(4).toList(),
                                role.snippet().strip()))
                        .toList()))
                .filter(employer -> !employer.roles().isEmpty())
                .toList();
    }

    private static List<CvStudy> studiesOf(List<ModelStudy> studies, VerbatimText source) {
        return nonNull(studies).stream()
                .filter(study -> present(study.title()) && source.contains(study.snippet()))
                .map(study -> new CvStudy(study.title().strip(), copied(study.line(), source),
                        copied(study.dates(), source), study.snippet().strip()))
                .toList();
    }

    /** A value kept only where it is in the CV as given; anything reworded becomes nothing rather than a guess. */
    private static String copied(String value, VerbatimText source) {
        return present(value) && source.contains(value) ? value.strip() : null;
    }

    private static boolean present(String value) {
        return value != null && !value.isBlank();
    }

    private static <T> List<T> nonNull(List<T> values) {
        return values == null ? List.of() : values.stream().filter(Objects::nonNull).toList();
    }

    private record ModelAnswer(ModelRole currentRole, List<ModelLanguage> languages, List<ModelEmployer> employers,
                               List<ModelStudy> education, List<ModelStudy> training) {}

    private record ModelRole(String title, String company, String snippet) {}

    private record ModelLanguage(String language, String level, String snippet) {}

    private record ModelEmployer(String name, List<ModelEmployerRole> roles) {}

    private record ModelEmployerRole(String title, String dates, String remit, List<String> achievements,
                                     String snippet) {}

    /** Education answers a school and its qualification, training a name and its detail; one record reads both. */
    private record ModelStudy(String school, String qualification, String name, String detail, String dates,
                              String snippet) {

        String title() {
            return present(name) ? name : school;
        }

        String line() {
            return present(detail) ? detail : qualification;
        }
    }
}
