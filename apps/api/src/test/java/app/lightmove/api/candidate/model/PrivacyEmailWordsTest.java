package app.lightmove.api.candidate.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;

class PrivacyEmailWordsTest {

    @Test
    void fillsEveryVariableAndKeepsDollarSignsLiteral() {
        FilledPrivacyEmail filled = new PrivacyEmailWords("Ends {{ endsOn }}", "Dear {{firstName}}, {{firmName}}", true)
                .filledWith(Map.of("endsOn", "1 May 2027", "firstName", "Noor", "firmName", "Acme $1"));

        assertThat(filled.subject()).isEqualTo("Ends 1 May 2027");
        assertThat(filled.body()).isEqualTo("Dear Noor, Acme $1");
        assertThat(filled.custom()).isTrue();
    }

    @Test
    void matchesAnyBracedName() {
        assertThat(PrivacyEmailWords.VARIABLE.matcher("{{first_name}}").matches()).isTrue();
        assertThat(PrivacyEmailWords.VARIABLE.matcher("{{ agreed-on }}").matches()).isTrue();
    }
}
