package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.confidentialreport.constant.NarrativePart;
import app.lightmove.api.core.llm.service.EvalCheck;
import app.lightmove.api.core.llm.service.EvalSubject;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/** The report narrative as an eval run asks it: a case's material through the writer, scored by its checks. */
@Component
@RequiredArgsConstructor
class ReportNarrativeEvalSubject implements EvalSubject {

    private static final Map<String, NarrativePart> PARTS = Map.of(
            "summary", NarrativePart.SUMMARY, "brings", NarrativePart.BRINGS,
            "workingStyle", NarrativePart.WORKING_STYLE, "motivation", NarrativePart.MOTIVATION);

    private final ReportNarrativeWriter writer;

    @Override
    public String promptId() {
        return ReportNarrativeWriter.PROMPT_ID;
    }

    @Override
    public List<String> problemsOf(JsonNode input, JsonNode expected) {
        List<String> problems = new ArrayList<>();
        if (input == null || input.path("position").asString("").isBlank()) {
            problems.add("input.position must name the position");
        }
        if (input == null || !input.path("parts").isArray() || input.path("parts").isEmpty()) {
            problems.add("input.parts must list the parts to write");
        } else {
            input.path("parts").forEach(part -> {
                if (!PARTS.containsKey(part.asString(""))) {
                    problems.add("input.parts holds " + part + ", which is not summary, brings, workingStyle or motivation");
                }
            });
        }
        return problems;
    }

    @Override
    public void answer(JsonNode input) {
        Set<NarrativePart> wanted = EnumSet.noneOf(NarrativePart.class);
        input.path("parts").forEach(part -> wanted.add(PARTS.get(part.asString(""))));
        writer.write(input.path("position").asString(""), wanted, input.path("cv").asString(""),
                input.path("transcripts").asString(""), input.path("notes").asString(""));
    }

    @Override
    public List<EvalCheck> checks() {
        return ReportNarrativeChecks.ALL;
    }
}
