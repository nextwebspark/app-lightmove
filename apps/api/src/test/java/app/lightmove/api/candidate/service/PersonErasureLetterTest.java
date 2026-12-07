package app.lightmove.api.candidate.service;

import static org.assertj.core.api.Assertions.assertThat;

import app.lightmove.api.candidate.constant.ErasedHolding;
import app.lightmove.api.candidate.dto.PersonErasureConfirmationResponse;
import app.lightmove.api.candidate.model.DataRequest;
import app.lightmove.api.candidate.model.ErasureConfirmation;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PersonErasureLetterTest {

    private static final Instant ERASED_AT = Instant.parse("2026-12-07T10:15:00Z");

    @Test
    @DisplayName("the letter lists only what was held, names the request, and gives the firm's privacy contact")
    void saysWhatWentAndWhatIsKept() {
        PersonErasureConfirmationResponse letter = PersonErasureLetter.of(new ErasureConfirmation("Noor Haddad",
                "Haddad & Partners Ltd", "privacy@partners.example", "Sara Admin", ERASED_AT,
                new DataRequest("DSR-14", LocalDate.parse("2026-12-01")),
                Map.of(ErasedHolding.POSITIONS, 1L, ErasedHolding.DOCUMENTS, 2L, ErasedHolding.FILES, 3L,
                        ErasedHolding.NOTES, 0L),
                true));

        assertThat(letter.fileName()).isEqualTo("deletion-confirmation-noor-haddad-2026-12-07.html");
        assertThat(letter.text())
                .contains("Your request: received 1 December 2026", "Our reference: DSR-14",
                        "On 7 December 2026, Haddad & Partners Ltd permanently deleted", "as you asked",
                        "1 position you were considered for", "2 documents (3 files)", "a one-way code",
                        "write to privacy@partners.example", "Deleted by Sara Admin, for Haddad & Partners Ltd.")
                .doesNotContain("note our team wrote", "emails exchanged with you", "meeting", "task");
    }

    @Test
    @DisplayName("an erasure answering no logged request, and keeping nothing to recognise them, promises neither")
    void promisesOnlyWhatHappened() {
        String text = PersonErasureLetter.of(new ErasureConfirmation("Noor Haddad", "Partners", null, "Sara Admin",
                ERASED_AT, DataRequest.NONE, Map.of(), false)).text();

        assertThat(text).doesNotContain("Your request", "Our reference", "as you asked", "one-way code")
                .contains("reply to the person who sent it to you");
    }

    @Test
    @DisplayName("every typed value is escaped on the page, so a name cannot carry markup into the letter")
    void escapesThePage() {
        String html = PersonErasureLetter.of(new ErasureConfirmation("<script>alert(1)</script>", "A & B", null,
                "Sara <b>Admin</b>", ERASED_AT, DataRequest.NONE, Map.of(), true)).html();

        assertThat(html).contains("&lt;script&gt;alert(1)&lt;/script&gt;", "A &amp; B", "Sara &lt;b&gt;Admin")
                .doesNotContain("<script>", "<b>");
    }
}
