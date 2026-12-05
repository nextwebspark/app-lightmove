package app.lightmove.api.confidentialreport.service;

import static app.lightmove.api.confidentialreport.service.NullSafe.withoutNulls;

import app.lightmove.api.confidentialreport.model.DraftEvidence;
import app.lightmove.api.confidentialreport.model.TemplatePartJob;
import app.lightmove.api.confidentialreport.model.WrittenPart;
import app.lightmove.api.core.llm.model.BlockedAnswer;
import app.lightmove.api.core.llm.service.StructuredPrompt;
import app.lightmove.api.core.llm.service.StructuredPromptFactory;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/**
 * One model call writing the parts a firm's own template asks for, each to its instruction; code keeps a part only
 * where a passage it cites is in the material word for word and it states nothing {@link SensitiveAsks} holds back, as
 * the narrative's are.
 */
@Slf4j
@Service
public class TemplatePartsWriter {

    static final String PROMPT_ID = "confidential-report-template-parts";

    /** More is a template asking for more than one report should write; the rest wait for the researcher. */
    static final int MOST_PARTS = 60;

    static final String USER_MESSAGE = """
            THE POSITION
            {position}

            WRITE IN {language}

            THE PARTS (id | label | instruction | the item it is for, where it repeats)
            {parts}

            THE CV (email addresses and phone numbers removed)
            {cv}

            CALL TRANSCRIPTS (newest first; time into the call, speaker, words)
            {transcripts}

            NOTES ON FILE (the team's own, newest first)
            {notes}
            """;

    private static final String BLOCKED = "{\"parts\":[{\"id\":\"" + BlockedAnswer.MARKER + "\"}]}";
    private static final String NONE = "(none)";
    private static final String NO_CV_CHOSEN = "No CV was chosen. The career on the record:\n";

    private final StructuredPrompt prompt;

    public TemplatePartsWriter(StructuredPromptFactory prompts) {
        this.prompt = prompts.create(PROMPT_ID, BLOCKED);
    }

    /**
     * Each part written and grounded, by id. Throws when the model cannot be reached; a prompt the guard stopped is
     * asked again without the transcripts, and stopped again, nothing is written.
     */
    Map<String, WrittenPart> write(String position, String language, List<TemplatePartJob> jobs, String cv,
                                   String transcripts, String notes) {
        return written(position, language, jobs, cv, cv, transcripts, notes);
    }

    /** As {@link #write}, from the career the record holds; the line saying so is the prompt's, never a source. */
    Map<String, WrittenPart> writeWithoutCv(String position, String language, List<TemplatePartJob> jobs,
                                            String careerOnRecord, String transcripts, String notes) {
        String shown = StringUtils.hasText(careerOnRecord) ? NO_CV_CHOSEN + careerOnRecord : careerOnRecord;
        return written(position, language, jobs, shown, careerOnRecord, transcripts, notes);
    }

    private Map<String, WrittenPart> written(String position, String language, List<TemplatePartJob> jobs,
                                             String career, String quotableCareer, String transcripts, String notes) {
        List<TemplatePartJob> asked = jobs.stream().limit(MOST_PARTS).toList();
        if (asked.isEmpty()) {
            return Map.of();
        }
        ModelAnswer answered = ask(position, language, asked, career, transcripts, notes);
        if (answered != null && withoutNulls(answered.parts()).stream()
                .anyMatch(part -> BlockedAnswer.matches(part.id()))) {
            if (StringUtils.hasText(transcripts)) {
                log.info("The template parts were asked again without the call transcripts the guard stopped");
                return written(position, language, asked, career, quotableCareer, "", notes);
            }
            return Map.of();
        }
        if (answered == null) {
            return Map.of();
        }
        Set<String> wanted = asked.stream().map(TemplatePartJob::id).collect(Collectors.toSet());
        VerbatimText material = QuotableMaterial.of(quotableCareer, transcripts, notes);
        Map<String, WrittenPart> written = new LinkedHashMap<>();
        int heldBack = 0;
        for (ModelPart part : withoutNulls(answered.parts())) {
            if (part.id() == null || !wanted.contains(part.id()) || !StringUtils.hasText(part.text())) {
                continue;
            }
            if (SensitiveAsks.statesWhatIsNeverWritten(part.text())) {
                heldBack++;
                continue;
            }
            List<DraftEvidence> evidence = new ArrayList<>();
            for (ModelSource source : withoutNulls(part.sources())) {
                if (source.quote() != null && material.grounds(source.quote())) {
                    evidence.add(new DraftEvidence(StringUtils.hasText(source.from()) ? source.from().strip()
                            : "Source", source.quote().strip()));
                }
            }
            if (!evidence.isEmpty()) {
                written.putIfAbsent(part.id(), new WrittenPart(part.text().strip(), evidence));
            }
        }
        if (heldBack > 0) {
            log.info("{} written template parts were not kept: they stated what is never written about a person",
                    heldBack);
        }
        return written;
    }

    private ModelAnswer ask(String position, String language, List<TemplatePartJob> jobs, String cv,
                            String transcripts, String notes) {
        return prompt.ask(ModelAnswer.class, user -> user.text(USER_MESSAGE)
                .param("position", position)
                .param("language", languageOf(language))
                .param("parts", jobs.stream().map(TemplatePartsWriter::lineOf).collect(Collectors.joining("\n")))
                .param("cv", StringUtils.hasText(cv) ? cv : NONE)
                .param("transcripts", StringUtils.hasText(transcripts) ? transcripts : NONE)
                .param("notes", StringUtils.hasText(notes) ? notes : NONE));
    }

    private static String lineOf(TemplatePartJob job) {
        return "- " + job.id() + " | " + flat(job.label()) + " | " + flat(job.instruction())
                + (job.forItem() == null ? "" : " | " + flat(job.forItem()));
    }

    private static String flat(String text) {
        return text.replaceAll("\\s+", " ").replace("|", "/").strip();
    }

    /** The template's language by its name, so "en" is never read as a word. */
    private static String languageOf(String code) {
        String name = Locale.forLanguageTag(code).getDisplayLanguage(Locale.ENGLISH);
        return (name.isBlank() ? "English" : name).toUpperCase(Locale.ROOT);
    }

    private record ModelAnswer(List<ModelPart> parts) {}

    private record ModelPart(String id, String text, List<ModelSource> sources) {}

    private record ModelSource(String from, String quote) {}
}
