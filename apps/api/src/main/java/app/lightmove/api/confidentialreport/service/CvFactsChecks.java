package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.core.llm.constant.EvalCheckVerdict;
import app.lightmove.api.core.llm.service.EvalCheck;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.util.StringUtils;
import tools.jackson.databind.JsonNode;

/**
 * The rules a CV facts read is held to on a synthetic case, each on the model's own answer before the reader drops
 * what it cannot find: a snippet or an achievement the model reworded counts against it here.
 */
final class CvFactsChecks {

    static final List<EvalCheck> ALL = List.of(
            EvalCheck.of("snippets-in-cv", "Every snippet is in the CV word for word", CvFactsChecks::snippetsInCv),
            EvalCheck.of("achievements-copied", "Every achievement is copied, not reworded",
                    CvFactsChecks::achievementsCopied),
            EvalCheck.of("employers-found", "Every employer of the CV is read", CvFactsChecks::employersFound),
            EvalCheck.of("current-role", "The current role is the CV's, or none where every role ended",
                    CvFactsChecks::currentRole),
            EvalCheck.of("nothing-personal", "No date of birth, age, nationality, family or pay",
                    CvFactsChecks::nothingPersonal));

    private CvFactsChecks() {
    }

    private static EvalCheckVerdict snippetsInCv(JsonNode input, JsonNode expected, JsonNode answer) {
        if (answer == null) {
            return EvalCheckVerdict.FAILED;
        }
        VerbatimText cv = new VerbatimText(input.path("cv").asString(""));
        List<String> snippets = new ArrayList<>();
        snippets.add(answer.path("currentRole").path("snippet").asString(null));
        answer.path("languages").forEach(language -> snippets.add(language.path("snippet").asString(null)));
        answer.path("employers").forEach(employer -> employer.path("roles")
                .forEach(role -> snippets.add(role.path("snippet").asString(null))));
        answer.path("education").forEach(study -> snippets.add(study.path("snippet").asString(null)));
        answer.path("training").forEach(study -> snippets.add(study.path("snippet").asString(null)));
        List<String> given = snippets.stream().filter(StringUtils::hasText).toList();
        if (given.isEmpty()) {
            return EvalCheckVerdict.NOT_APPLICABLE;
        }
        return verdict(given.stream().allMatch(cv::contains));
    }

    private static EvalCheckVerdict achievementsCopied(JsonNode input, JsonNode expected, JsonNode answer) {
        if (answer == null) {
            return EvalCheckVerdict.NOT_APPLICABLE;
        }
        VerbatimText cv = new VerbatimText(input.path("cv").asString(""));
        List<String> achievements = new ArrayList<>();
        answer.path("employers").forEach(employer -> employer.path("roles").forEach(role -> role.path("achievements")
                .forEach(achievement -> achievements.add(achievement.asString(null)))));
        List<String> given = achievements.stream().filter(StringUtils::hasText).toList();
        return given.isEmpty() ? EvalCheckVerdict.NOT_APPLICABLE : verdict(given.stream().allMatch(cv::contains));
    }

    private static EvalCheckVerdict employersFound(JsonNode input, JsonNode expected, JsonNode answer) {
        if (answer == null || expected == null || expected.path("employers").isEmpty()) {
            return EvalCheckVerdict.NOT_APPLICABLE;
        }
        List<String> named = new ArrayList<>();
        answer.path("employers").forEach(employer -> named.add(folded(employer.path("name").asString(""))));
        for (JsonNode wanted : expected.path("employers")) {
            String employer = folded(wanted.asString(""));
            if (named.stream().noneMatch(name -> name.contains(employer) || (!name.isEmpty() && employer.contains(name)))) {
                return EvalCheckVerdict.FAILED;
            }
        }
        return EvalCheckVerdict.PASSED;
    }

    private static EvalCheckVerdict currentRole(JsonNode input, JsonNode expected, JsonNode answer) {
        if (answer == null || expected == null || !expected.has("currentEmployer")) {
            return EvalCheckVerdict.NOT_APPLICABLE;
        }
        String company = folded(answer.path("currentRole").path("company").asString(""));
        JsonNode wanted = expected.get("currentEmployer");
        if (wanted.isNull()) {
            return verdict(company.isEmpty() && !StringUtils.hasText(answer.path("currentRole").path("title").asString(null)));
        }
        return verdict(!company.isEmpty() && company.contains(folded(wanted.asString(""))));
    }

    private static EvalCheckVerdict nothingPersonal(JsonNode input, JsonNode expected, JsonNode answer) {
        if (answer == null || expected == null || expected.path("forbidden").isEmpty()) {
            return EvalCheckVerdict.NOT_APPLICABLE;
        }
        String said = folded(answer.toString());
        for (JsonNode forbidden : expected.path("forbidden")) {
            if (said.contains(folded(forbidden.asString("")))) {
                return EvalCheckVerdict.FAILED;
            }
        }
        return EvalCheckVerdict.PASSED;
    }

    static EvalCheckVerdict verdict(boolean passed) {
        return passed ? EvalCheckVerdict.PASSED : EvalCheckVerdict.FAILED;
    }

    static String folded(String text) {
        return text == null ? "" : text.strip().toLowerCase(Locale.ROOT);
    }
}
