package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.confidentialreport.constant.NarrativePart;
import app.lightmove.api.confidentialreport.model.DraftEvidence;
import app.lightmove.api.confidentialreport.model.ReportNarrative;
import app.lightmove.api.confidentialreport.model.WrittenPart;
import app.lightmove.api.core.llm.model.BlockedAnswer;
import app.lightmove.api.core.llm.service.StructuredPrompt;
import app.lightmove.api.core.llm.service.StructuredPromptFactory;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * One model call writing the parts of a report's evaluation the assessment's own report lacks — summary, what they
 * bring, working style, motivation — from the CV, the calls and the notes. Each part cites the passages it rests on;
 * code keeps a part only where at least one of them is in the material word for word, so nothing ungrounded is drafted.
 */
@Slf4j
@Service
public class ReportNarrativeWriter {

    static final String PROMPT_ID = "confidential-report-narrative";

    private static final String BLOCKED = "{\"summary\":{\"text\":\"" + BlockedAnswer.MARKER + "\"}}";

    static final String USER_MESSAGE = """
            THE POSITION
            {position}

            WRITE THESE PARTS, AND LEAVE EVERY OTHER PART NULL
            {parts}

            THE CV (email addresses and phone numbers removed)
            {cv}

            CALL TRANSCRIPTS (newest first; time into the call, speaker, words)
            {transcripts}

            NOTES ON FILE (the team's own, newest first)
            {notes}
            """;

    private static final String NONE = "(none)";

    private final StructuredPrompt prompt;

    public ReportNarrativeWriter(StructuredPromptFactory prompts) {
        this.prompt = prompts.create(PROMPT_ID, BLOCKED);
    }

    /**
     * Throws when the model cannot be reached. A prompt the guard stopped is asked again without the transcripts,
     * where anyone in a call may have said anything; stopped again, nothing is written and every part waits for the
     * researcher.
     */
    ReportNarrative write(String position, Set<NarrativePart> wanted, String cv, String transcripts, String notes) {
        if (wanted.isEmpty()) {
            return ReportNarrative.NONE;
        }
        ModelAnswer answered = ask(position, wanted, cv, transcripts, notes);
        if (answered != null && answered.summary() != null && BlockedAnswer.matches(answered.summary().text())) {
            if (present(transcripts)) {
                log.info("The report narrative was asked again without the call transcripts the guard stopped");
                return write(position, wanted, cv, "", notes);
            }
            return ReportNarrative.NONE;
        }
        if (answered == null) {
            return ReportNarrative.NONE;
        }
        VerbatimText material = new VerbatimText(String.join("\n", orEmpty(cv), orEmpty(transcripts), orEmpty(notes)));
        Map<NarrativePart, WrittenPart> parts = new EnumMap<>(NarrativePart.class);
        grounded(answered.summary(), material).filter(part -> wanted.contains(NarrativePart.SUMMARY))
                .ifPresent(part -> parts.put(NarrativePart.SUMMARY, part));
        grounded(answered.workingStyle(), material).filter(part -> wanted.contains(NarrativePart.WORKING_STYLE))
                .ifPresent(part -> parts.put(NarrativePart.WORKING_STYLE, part));
        grounded(answered.motivation(), material).filter(part -> wanted.contains(NarrativePart.MOTIVATION))
                .ifPresent(part -> parts.put(NarrativePart.MOTIVATION, part));
        if (wanted.contains(NarrativePart.BRINGS) && answered.brings() != null) {
            String points = nonNull(answered.brings().points()).stream().filter(ReportNarrativeWriter::present)
                    .map(String::strip).limit(4).collect(Collectors.joining("\n"));
            grounded(new ModelPart(points, answered.brings().sources()), material)
                    .ifPresent(part -> parts.put(NarrativePart.BRINGS, part));
        }
        return new ReportNarrative(parts);
    }

    private ModelAnswer ask(String position, Set<NarrativePart> wanted, String cv, String transcripts, String notes) {
        return prompt.ask(ModelAnswer.class, user -> user.text(USER_MESSAGE)
                .param("position", position)
                .param("parts", wanted.stream().map(ReportNarrativeWriter::askFor).collect(Collectors.joining("\n")))
                .param("cv", present(cv) ? cv : NONE)
                .param("transcripts", present(transcripts) ? transcripts : NONE)
                .param("notes", present(notes) ? notes : NONE));
    }

    private static String askFor(NarrativePart part) {
        return switch (part) {
            case SUMMARY -> "- summary";
            case BRINGS -> "- brings";
            case WORKING_STYLE -> "- workingStyle";
            case MOTIVATION -> "- motivation";
        };
    }

    /** The part with the passages found in the material; none found, the part is not kept. */
    private static Optional<WrittenPart> grounded(ModelPart part, VerbatimText material) {
        if (part == null || !present(part.text())) {
            return Optional.empty();
        }
        List<DraftEvidence> evidence = new ArrayList<>();
        for (ModelSource source : nonNull(part.sources())) {
            if (material.contains(source.quote())) {
                evidence.add(new DraftEvidence(present(source.from()) ? source.from().strip() : "Source",
                        source.quote().strip()));
            }
        }
        return evidence.isEmpty() ? Optional.empty()
                : Optional.of(new WrittenPart(part.text().strip(), evidence));
    }

    private static boolean present(String value) {
        return value != null && !value.isBlank();
    }

    private static String orEmpty(String value) {
        return value == null ? "" : value;
    }

    private static <T> List<T> nonNull(List<T> values) {
        return values == null ? List.of() : values.stream().filter(Objects::nonNull).toList();
    }

    private record ModelAnswer(ModelPart summary, ModelPoints brings, ModelPart workingStyle, ModelPart motivation) {}

    private record ModelPart(String text, List<ModelSource> sources) {}

    private record ModelPoints(List<String> points, List<ModelSource> sources) {}

    private record ModelSource(String from, String quote) {}
}
