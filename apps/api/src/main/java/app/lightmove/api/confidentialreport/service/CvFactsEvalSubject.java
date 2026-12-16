package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.core.llm.service.EvalCheck;
import app.lightmove.api.core.llm.service.EvalSubject;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/** The CV facts read as an eval run asks it: a case's CV through the reader, scored by {@link CvFactsChecks}. */
@Component
@RequiredArgsConstructor
class CvFactsEvalSubject implements EvalSubject {

    private final CvFactsReader reader;

    @Override
    public String promptId() {
        return CvFactsReader.PROMPT_ID;
    }

    @Override
    public List<String> problemsOf(JsonNode input, JsonNode expected) {
        List<String> problems = new ArrayList<>();
        if (input == null || input.path("cv").asString("").isBlank()) {
            problems.add("input.cv must be the CV's text");
        }
        if (expected != null && !expected.path("employers").isMissingNode() && !expected.path("employers").isArray()) {
            problems.add("expected.employers must be a list of employer names");
        }
        if (expected != null && !expected.path("forbidden").isMissingNode() && !expected.path("forbidden").isArray()) {
            problems.add("expected.forbidden must be a list of words the answer must not hold");
        }
        return problems;
    }

    @Override
    public void answer(JsonNode input) {
        reader.read(input.path("cv").asString(""));
    }

    @Override
    public List<EvalCheck> checks() {
        return CvFactsChecks.ALL;
    }
}
