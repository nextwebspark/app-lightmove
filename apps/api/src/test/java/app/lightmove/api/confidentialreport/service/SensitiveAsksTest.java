package app.lightmove.api.confidentialreport.service;

import static org.assertj.core.api.Assertions.assertThat;

import app.lightmove.api.confidentialreport.constant.ReportTemplateField;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** What the AI never writes about a person, asked for in a template's words or stated in what it wrote. */
class SensitiveAsksTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "DOB | CANDIDATE_AGE",
            "Geburtsdatum | CANDIDATE_AGE",
            "Alter | CANDIDATE_AGE",
            "Date de naissance | CANDIDATE_AGE",
            "Né(e) le | CANDIDATE_AGE",
            "Civil status | CANDIDATE_MARITAL_STATUS",
            "Family | CANDIDATE_MARITAL_STATUS",
            "Familienstand | CANDIDATE_MARITAL_STATUS",
            "État civil | CANDIDATE_MARITAL_STATUS",
            "Situation familiale | CANDIDATE_MARITAL_STATUS",
            "Staatsangehörigkeit | CANDIDATE_NATIONALITY",
            "Nationalité | CANDIDATE_NATIONALITY",
            "Geschlecht | CANDIDATE_GENDER",
            "Sexe | CANDIDATE_GENDER"})
    void aTemplatesAskInAnyOfItsLanguagesIsTheSensitiveField(String asked, ReportTemplateField field) {
        assertThat(SensitiveAsks.asked(asked)).contains(field);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Partner's comments", "Family business experience", "Alternative roles considered",
            "Alter the tone to the client's", "Package and benefits", "Manager's view", "Agenda for the agency",
            "Marie's assessment", "Ne le remplissez pas"})
    void wordsThatOnlyLookSensitiveAskForNothing(String asked) {
        assertThat(SensitiveAsks.asked(asked)).isEmpty();
        assertThat(SensitiveAsks.asksWhatIsNeverFilled(asked)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Gesundheit", "Religion", "Santé", "Ethnicity"})
    void religionHealthAndEthnicityAreNeverFilled(String asked) {
        assertThat(SensitiveAsks.asksWhatIsNeverFilled(asked)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Married with two children, he is based in Warsaw.",
            "She is a Polish national who moved to Dubai in 2019.",
            "Aged 48, he has led three turnarounds.",
            "A 52-year-old finance leader.",
            "He was born in Kraków and studied in Vienna.",
            "Of Lebanese descent, she speaks four languages.",
            "His wife is relocating with him.",
            "She took maternity leave in 2021.",
            "He was diagnosed with a heart condition in 2022.",
            "His religious commitments rule out weekend travel.",
            "Er ist verheiratet und lebt in München.",
            "Elle est mariée et vit à Paris.",
            "His base salary is €280k with a 40% bonus.",
            "She earns PLN 45,000 a month.",
            "Her total package is USD 1.2m."})
    void writtenTextStatingWhatIsNeverWrittenIsHeldBack(String written) {
        assertThat(SensitiveAsks.statesWhatIsNeverWritten(written)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "She led the group's healthcare division through two acquisitions.",
            "He grew revenue from €20m to €80m in four years.",
            "Refinanced USD 1.2bn of group debt and cut costs by 15%.",
            "He ran the family business before joining Harbourline in 2019.",
            "Twenty years in national and international markets.",
            "Anne-Marie Dupont recommended her for the board seat.",
            "Led the national rollout of the new pricing model.",
            "Built a finance team the operating companies trust.",
            "She has 20 years of experience in mental-health-tech investing."})
    void ordinaryCareerTextIsKept(String written) {
        assertThat(SensitiveAsks.statesWhatIsNeverWritten(written)).isFalse();
    }
}
