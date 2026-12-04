package app.lightmove.api.confidentialreport.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The names a created report is filed under. */
class ConfidentialReportFilerTest {

    @Test
    @DisplayName("named as the mockup names it, and however long the record's values, within the document's columns")
    void theDocumentIsNamedWithinItsColumns() {
        assertThat(ConfidentialReportFiler.documentTitleOf("Chief Financial Officer"))
                .isEqualTo("Confidential report · Chief Financial Officer");
        assertThat(ConfidentialReportFiler.fileNameOf(" Fatima  Al Mazrouei "))
                .isEqualTo("Fatima_Al_Mazrouei_Confidential_report.docx");

        assertThat(ConfidentialReportFiler.documentTitleOf("T".repeat(400))).hasSize(255);
        assertThat(ConfidentialReportFiler.fileNameOf("N".repeat(400))).hasSizeLessThanOrEqualTo(255)
                .endsWith("_Confidential_report.docx");
    }
}
