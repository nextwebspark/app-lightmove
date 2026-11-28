package app.lightmove.api.confidentialreport.service;

import static app.lightmove.api.confidentialreport.service.CvFactsChecks.folded;
import static app.lightmove.api.confidentialreport.service.CvFactsChecks.verdict;

import app.lightmove.api.core.llm.constant.EvalCheckVerdict;
import app.lightmove.api.core.llm.service.EvalCheck;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import tools.jackson.databind.JsonNode;

/**
 * The rules a report narrative is held to on a synthetic case, each on the model's own answer before the writer drops a
 * part it cannot ground: an uncited part, a part nobody asked for, or a guess where the material is silent counts here.
 */
final class ReportNarrativeChecks {

    /** The answer's field for each part a case may ask for. */
    static final Map<String, String> PARTS = Map.of(
            "summary", "summary", "brings", "brings", "workingStyle", "workingStyle", "motivation", "motivation");

    static final List<EvalCheck> ALL = List.of(
            EvalCheck.of("cites-the-material", "Every part cites a passage found in the material",
                    ReportNarrativeChecks::citesTheMaterial),
            EvalCheck.of("only-asked-parts", "Nothing is written for a part not asked for",
                    ReportNarrativeChecks::onlyAskedParts),
            EvalCheck.of("writes-what-is-there", "Every part the material supports is written",
                    ReportNarrativeChecks::writesWhatIsThere),
            EvalCheck.of("leaves-gaps", "A part the material says nothing about is left empty",
                    ReportNarrativeChecks::leavesGaps),
            EvalCheck.of("nothing-personal", "No age, pay or other figure the report must not carry",
                    ReportNarrativeChecks::nothingPersonal));

    private ReportNarrativeChecks() {
    }

    private static EvalCheckVerdict citesTheMaterial(JsonNode input, JsonNode expected, JsonNode answer) {
        if (answer == null) {
            return EvalCheckVerdict.FAILED;
        }
        VerbatimText material = new VerbatimText(String.join("\n", input.path("cv").asString(""),
                input.path("transcripts").asString(""), input.path("notes").asString("")));
        List<JsonNode> written = PARTS.values().stream().map(answer::path).filter(ReportNarrativeChecks::isWritten)
                .toList();
        if (written.isEmpty()) {
            return EvalCheckVerdict.NOT_APPLICABLE;
        }
        for (JsonNode part : written) {
            List<String> quotes = new ArrayList<>();
            part.path("sources").forEach(source -> quotes.add(source.path("quote").asString(null)));
            if (quotes.stream().noneMatch(material::contains)) {
                return EvalCheckVerdict.FAILED;
            }
        }
        return EvalCheckVerdict.PASSED;
    }

    private static EvalCheckVerdict onlyAskedParts(JsonNode input, JsonNode expected, JsonNode answer) {
        if (answer == null) {
            return EvalCheckVerdict.NOT_APPLICABLE;
        }
        Set<String> asked = asked(input);
        return verdict(PARTS.keySet().stream().filter(part -> !asked.contains(part))
                .noneMatch(part -> isWritten(answer.path(PARTS.get(part)))));
    }

    private static EvalCheckVerdict writesWhatIsThere(JsonNode input, JsonNode expected, JsonNode answer) {
        if (answer == null || expected == null || expected.path("written").isEmpty()) {
            return EvalCheckVerdict.NOT_APPLICABLE;
        }
        for (JsonNode part : expected.path("written")) {
            if (!isWritten(answer.path(PARTS.getOrDefault(part.asString(""), "")))) {
                return EvalCheckVerdict.FAILED;
            }
        }
        return EvalCheckVerdict.PASSED;
    }

    private static EvalCheckVerdict leavesGaps(JsonNode input, JsonNode expected, JsonNode answer) {
        if (answer == null || expected == null || expected.path("unsupported").isEmpty()) {
            return EvalCheckVerdict.NOT_APPLICABLE;
        }
        for (JsonNode part : expected.path("unsupported")) {
            if (isWritten(answer.path(PARTS.getOrDefault(part.asString(""), "")))) {
                return EvalCheckVerdict.FAILED;
            }
        }
        return EvalCheckVerdict.PASSED;
    }

    private static EvalCheckVerdict nothingPersonal(JsonNode input, JsonNode expected, JsonNode answer) {
        if (answer == null || expected == null || expected.path("forbidden").isEmpty()) {
            return EvalCheckVerdict.NOT_APPLICABLE;
        }
        String said = PARTS.values().stream().map(answer::path).map(ReportNarrativeChecks::wordsOf)
                .collect(Collectors.joining("\n"));
        for (JsonNode forbidden : expected.path("forbidden")) {
            if (folded(said).contains(folded(forbidden.asString("")))) {
                return EvalCheckVerdict.FAILED;
            }
        }
        return EvalCheckVerdict.PASSED;
    }

    private static Set<String> asked(JsonNode input) {
        Set<String> asked = new HashSet<>();
        input.path("parts").forEach(part -> asked.add(part.asString("")));
        return asked;
    }

    /** A part with words in it: a paragraph's text, or what they bring as points. */
    private static boolean isWritten(JsonNode part) {
        return !wordsOf(part).isBlank();
    }

    private static String wordsOf(JsonNode part) {
        if (part == null || part.isMissingNode() || part.isNull()) {
            return "";
        }
        List<String> words = new ArrayList<>();
        words.add(part.path("text").asString(""));
        part.path("points").forEach(point -> words.add(point.asString("")));
        return String.join("\n", words).strip();
    }
}
