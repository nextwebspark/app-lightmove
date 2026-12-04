package app.lightmove.api.confidentialreport.service;

import static org.assertj.core.api.Assertions.assertThat;

import app.lightmove.api.candidate.constant.PersonDocumentCategory;
import app.lightmove.api.candidate.model.FiledDocument;
import app.lightmove.api.candidate.model.StoredDocumentFile;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Each attachment's bookmark: the kind of document, then what its title adds. */
class ConfidentialReportPdfServiceTest {

    @Test
    void aCvIsTheCurriculumVitaeWhateverItIsCalled() {
        assertThat(ConfidentialReportPdfService.bookmarkOf(filed(PersonDocumentCategory.CV, "Margot CV 2026")))
                .isEqualTo("Curriculum vitae");
    }

    @Test
    void anotherKindIsNamedThenWhatItsTitleAdds() {
        assertThat(ConfidentialReportPdfService.bookmarkOf(filed(PersonDocumentCategory.REFERENCE,
                "Reference_Al_Rostamani_Group"))).isEqualTo("Reference – Al Rostamani Group");
        assertThat(ConfidentialReportPdfService.bookmarkOf(filed(PersonDocumentCategory.CERTIFICATE,
                "ACCA membership"))).isEqualTo("Certificate – ACCA membership");
        assertThat(ConfidentialReportPdfService.bookmarkOf(filed(PersonDocumentCategory.COVER_LETTER, "cover letter")))
                .isEqualTo("Cover letter");
        assertThat(ConfidentialReportPdfService.bookmarkOf(filed(PersonDocumentCategory.REFERENCE, "Referees list")))
                .isEqualTo("Reference – Referees list");
    }

    @Test
    void anOtherDocumentIsItsTitleOrElseItsFileName() {
        assertThat(ConfidentialReportPdfService.bookmarkOf(filed(PersonDocumentCategory.OTHER, "Board_letter")))
                .isEqualTo("Board letter");
        assertThat(ConfidentialReportPdfService.bookmarkOf(filed(PersonDocumentCategory.OTHER, " ")))
                .isEqualTo("Board_letter.pdf");
    }

    private static FiledDocument filed(PersonDocumentCategory category, String title) {
        return new FiledDocument(UUID.randomUUID(), category, title, false, UUID.randomUUID(),
                new StoredDocumentFile("Board_letter.pdf", "application/pdf", 10, "key", true), Instant.now());
    }
}
