package app.lightmove.api.confidentialreport.service;

import static app.lightmove.api.confidentialreport.service.NullSafe.withoutNulls;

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
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/**
 * One model call writing the evaluation's parts nobody wrote; code keeps a part only where a passage it cites is in the
 * material word for word, so nothing ungrounded is drafted, and only where it states nothing {@link SensitiveAsks}
 * holds back.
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
    private static final String NO_CV_CHOSEN = "No CV was chosen. The career on the record:\n";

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
        return written(position, wanted, new Career(cv, cv), transcripts, notes);
    }

    /** As {@link #write}, from the career the record holds; the line saying so is the prompt's, never a source. */
    ReportNarrative writeWithoutCv(String position, Set<NarrativePart> wanted, String careerOnRecord,
                                   String transcripts, String notes) {
        String shown = StringUtils.hasText(careerOnRecord) ? NO_CV_CHOSEN + careerOnRecord : careerOnRecord;
        return written(position, wanted, new Career(shown, careerOnRecord), transcripts, notes);
    }

    private ReportNarrative written(String position, Set<NarrativePart> wanted, Career career, String transcripts,
                                    String notes) {
        if (wanted.isEmpty()) {
            return ReportNarrative.NONE;
        }
        ModelAnswer answered = ask(position, wanted, career.shown(), transcripts, notes);
        if (answered != null && answered.summary() != null && BlockedAnswer.matches(answered.summary().text())) {
            if (StringUtils.hasText(transcripts)) {
                log.info("The report narrative was asked again without the call transcripts the guard stopped");
                return written(position, wanted, career, "", notes);
            }
            return ReportNarrative.NONE;
        }
        if (answered == null) {
            return ReportNarrative.NONE;
        }
        VerbatimText material = QuotableMaterial.of(career.quotable(), transcripts, notes);
        Map<NarrativePart, WrittenPart> parts = new EnumMap<>(NarrativePart.class);
        grounded(answered.summary(), material).filter(part -> wanted.contains(NarrativePart.SUMMARY))
                .ifPresent(part -> parts.put(NarrativePart.SUMMARY, part));
        grounded(answered.workingStyle(), material).filter(part -> wanted.contains(NarrativePart.WORKING_STYLE))
                .ifPresent(part -> parts.put(NarrativePart.WORKING_STYLE, part));
        grounded(answered.motivation(), material).filter(part -> wanted.contains(NarrativePart.MOTIVATION))
                .ifPresent(part -> parts.put(NarrativePart.MOTIVATION, part));
        if (wanted.contains(NarrativePart.BRINGS) && answered.brings() != null) {
            String points = withoutNulls(answered.brings().points()).stream().filter(StringUtils::hasText)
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
                .param("cv", StringUtils.hasText(cv) ? cv : NONE)
                .param("transcripts", StringUtils.hasText(transcripts) ? transcripts : NONE)
                .param("notes", StringUtils.hasText(notes) ? notes : NONE));
    }

    private static String askFor(NarrativePart part) {
        return switch (part) {
            case SUMMARY -> "- summary";
            case BRINGS -> "- brings";
            case WORKING_STYLE -> "- workingStyle";
            case MOTIVATION -> "- motivation";
        };
    }

    /** The part with the passages found in the material; none found, or a part saying what is never written, none. */
    private static Optional<WrittenPart> grounded(ModelPart part, VerbatimText material) {
        if (part == null || !StringUtils.hasText(part.text())) {
            return Optional.empty();
        }
        if (SensitiveAsks.statesWhatIsNeverWritten(part.text())) {
            log.info("A drafted evaluation part was not kept: it stated what is never written about a person");
            return Optional.empty();
        }
        List<DraftEvidence> evidence = new ArrayList<>();
        for (ModelSource source : withoutNulls(part.sources())) {
            if (material.grounds(source.quote())) {
                evidence.add(new DraftEvidence(StringUtils.hasText(source.from()) ? source.from().strip() : "Source",
                        source.quote().strip()));
            }
        }
        return evidence.isEmpty() ? Optional.empty()
                : Optional.of(new WrittenPart(part.text().strip(), evidence));
    }

    /** The career as the prompt shows it, and the part of it a passage may be quoted from. */
    private record Career(String shown, String quotable) {}

    private record ModelAnswer(ModelPart summary, ModelPoints brings, ModelPart workingStyle, ModelPart motivation) {}

    private record ModelPart(String text, List<ModelSource> sources) {}

    private record ModelPoints(List<String> points, List<ModelSource> sources) {}

    private record ModelSource(String from, String quote) {}
}
