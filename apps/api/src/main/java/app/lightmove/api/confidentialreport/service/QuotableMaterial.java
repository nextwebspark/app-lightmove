package app.lightmove.api.confidentialreport.service;

import static app.lightmove.api.confidentialreport.service.NullSafe.orEmpty;

import app.lightmove.api.common.transcript.CallTranscriptText;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * What a written part may quote: the career, the words said in the calls and the notes' own text, never what
 * {@link ReportSourceReader} wrote around them. A call's heading, a speaker's name and a note's date are ours, and a
 * model copying one would ground anything it wrote.
 */
final class QuotableMaterial {

    private static final Pattern CALL_HEADING = Pattern.compile("Call of \\d{1,2} \\p{L}{3,4} \\d{4}");
    private static final Pattern SPOKEN_LINE = Pattern.compile("\\[?(?:\\d+:)?\\d{2}:\\d{2}]? .+?: (.*)");
    private static final Pattern NOTE_LINE = Pattern.compile("- \\d{1,2} \\p{L}{3,4} \\d{4}: (.*)");
    private static final String LEFT_OUT = CallTranscriptText.MIDDLE_LEFT_OUT.strip();

    private QuotableMaterial() {
    }

    static VerbatimText of(String career, String transcripts, String notes) {
        return new VerbatimText(String.join("\n", orEmpty(career), spokenWordsOf(transcripts), noteTextOf(notes)));
    }

    static String spokenWordsOf(String transcripts) {
        return orEmpty(transcripts).lines()
                .filter(line -> !CALL_HEADING.matcher(line.strip()).matches() && !line.strip().equals(LEFT_OUT))
                .map(line -> after(SPOKEN_LINE, line))
                .collect(Collectors.joining("\n"));
    }

    static String noteTextOf(String notes) {
        return orEmpty(notes).lines().map(line -> after(NOTE_LINE, line)).collect(Collectors.joining("\n"));
    }

    private static String after(Pattern prefixed, String line) {
        Matcher matcher = prefixed.matcher(line.strip());
        return matcher.matches() ? matcher.group(1) : line;
    }
}
