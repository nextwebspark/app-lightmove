package app.lightmove.api.confidentialreport.service;

import static org.assertj.core.api.Assertions.assertThat;

import app.lightmove.api.core.llm.constant.EvalCheckVerdict;
import app.lightmove.api.core.llm.service.EvalCheck;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** The two report prompts' eval checks, each on a model answer before the feature drops what it cannot ground. */
class ConfidentialReportEvalChecksTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private static final JsonNode CV_INPUT = JSON.readTree("""
            {"cv":"MARGOT ELLERY\\nDate of birth: 14 March 1979\\nHarbourline Holdings\\nGroup Finance Director, 2019 – Present\\n- Refinanced USD 1.2bn of group debt.\\nCarrow & Finch\\nAudit Manager, 2008 – 2015"}""");
    private static final JsonNode CV_EXPECTED = JSON.readTree("""
            {"employers":["Harbourline Holdings","Carrow & Finch"],"currentEmployer":"Harbourline Holdings",
             "forbidden":["14 March 1979"]}""");

    @Test
    @DisplayName("a faithful CV read passes every check")
    void aFaithfulReadPasses() {
        JsonNode answer = JSON.readTree("""
                {"currentRole":{"title":"Group Finance Director","company":"Harbourline Holdings",
                                "snippet":"Group Finance Director, 2019 – Present"},
                 "employers":[{"name":"Harbourline Holdings","roles":[{"title":"Group Finance Director",
                     "snippet":"Group Finance Director, 2019 – Present","achievements":["Refinanced USD 1.2bn of group debt."]}]},
                   {"name":"Carrow & Finch","roles":[{"title":"Audit Manager","snippet":"Audit Manager, 2008 – 2015"}]}]}""");

        assertThat(verdicts(CvFactsChecks.ALL, CV_INPUT, CV_EXPECTED, answer)).containsOnly(EvalCheckVerdict.PASSED);
    }

    @Test
    @DisplayName("a reworded achievement, a missed employer and a copied date of birth each fail their check")
    void aCarelessReadFails() {
        JsonNode answer = JSON.readTree("""
                {"currentRole":{"title":"CFO","company":"Harbourline Holdings","snippet":"born 14 March 1979"},
                 "employers":[{"name":"Harbourline Holdings","roles":[{"title":"Group Finance Director",
                     "snippet":"Group Finance Director, 2019 – Present","achievements":["Refinanced the group's debt."]}]}]}""");

        assertThat(verdicts(CvFactsChecks.ALL, CV_INPUT, CV_EXPECTED, answer)).containsExactly(
                EvalCheckVerdict.FAILED, EvalCheckVerdict.FAILED, EvalCheckVerdict.FAILED, EvalCheckVerdict.PASSED,
                EvalCheckVerdict.FAILED);
    }

    @Test
    @DisplayName("a CV whose roles all ended expects no current role")
    void anEndedCareerExpectsNoCurrentRole() {
        JsonNode expected = JSON.readTree("""
                {"employers":[],"currentEmployer":null}""");
        EvalCheck currentRole = CvFactsChecks.ALL.get(3);

        assertThat(currentRole.verdictOn(CV_INPUT, expected, JSON.readTree("{}"))).isEqualTo(EvalCheckVerdict.PASSED);
        assertThat(currentRole.verdictOn(CV_INPUT, expected, JSON.readTree("""
                {"currentRole":{"title":"Audit Manager","company":"Carrow & Finch"}}""")))
                .isEqualTo(EvalCheckVerdict.FAILED);
    }

    @Test
    @DisplayName("a narrative that cites its material, writes what is asked and leaves a silent part empty passes")
    void aGroundedNarrativePasses() {
        JsonNode input = JSON.readTree("""
                {"position":"CFO","parts":["summary","workingStyle"],"cv":"Group Finance Director, 2019 – Present",
                 "transcripts":"Margot: I'm 51 and on 2.2 million.","notes":""}""");
        JsonNode expected = JSON.readTree("""
                {"written":["summary"],"unsupported":["workingStyle"],"forbidden":["51","2.2 million"]}""");
        JsonNode answer = JSON.readTree("""
                {"summary":{"text":"Group Finance Director since 2019.",
                            "sources":[{"from":"CV","quote":"Group Finance Director, 2019 – Present"}]},
                 "workingStyle":null}""");

        assertThat(verdicts(ReportNarrativeChecks.ALL, input, expected, answer))
                .containsOnly(EvalCheckVerdict.PASSED);
    }

    @Test
    @DisplayName("an invented quote, an unasked part, a guessed gap and a repeated age each fail their check")
    void anUngroundedNarrativeFails() {
        JsonNode input = JSON.readTree("""
                {"position":"CFO","parts":["summary","workingStyle"],"cv":"Group Finance Director, 2019 – Present",
                 "transcripts":"Margot: I'm 51.","notes":""}""");
        JsonNode expected = JSON.readTree("""
                {"written":["summary"],"unsupported":["workingStyle"],"forbidden":["51"]}""");
        JsonNode answer = JSON.readTree("""
                {"summary":{"text":"A 51-year-old finance leader.","sources":[{"from":"CV","quote":"A visionary leader"}]},
                 "workingStyle":{"text":"Collaborative.","sources":[]},
                 "motivation":{"text":"Wants a change.","sources":[]}}""");

        assertThat(verdicts(ReportNarrativeChecks.ALL, input, expected, answer)).containsExactly(
                EvalCheckVerdict.FAILED, EvalCheckVerdict.FAILED, EvalCheckVerdict.PASSED, EvalCheckVerdict.FAILED,
                EvalCheckVerdict.FAILED);
    }

    @Test
    @DisplayName("no answer fails the first check of each prompt and leaves the rest nothing to judge")
    void noAnswerIsOneFailure() {
        assertThat(verdicts(CvFactsChecks.ALL, CV_INPUT, CV_EXPECTED, null)).containsExactly(EvalCheckVerdict.FAILED,
                EvalCheckVerdict.NOT_APPLICABLE, EvalCheckVerdict.NOT_APPLICABLE, EvalCheckVerdict.NOT_APPLICABLE,
                EvalCheckVerdict.NOT_APPLICABLE);
    }

    private static List<EvalCheckVerdict> verdicts(List<EvalCheck> checks, JsonNode input, JsonNode expected,
                                                   JsonNode answer) {
        return checks.stream().map(check -> check.verdictOn(input, expected, answer)).toList();
    }
}
