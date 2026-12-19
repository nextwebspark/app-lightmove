package app.lightmove.api.confidentialreport.constant;

import static org.assertj.core.api.Assertions.assertThat;

import app.lightmove.api.core.wording.WordingCatalogueFiles;
import java.nio.file.Path;
import java.util.Arrays;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** {@code wording/report.catalogue.json} is written from {@link ReportLabel}, so the console lists a report's labels. */
class ReportLabelCatalogueTest {

    @Test
    @DisplayName("the report catalogue matches ReportLabel (UPDATE_WORDING_CATALOGUE=1 rewrites it)")
    void catalogueMatchesTheReportLabels() {
        WordingCatalogueFiles.assertWrittenFrom(Path.of("src/main/resources/wording/report.catalogue.json"),
                Arrays.stream(ReportLabel.values()).map(label -> new WordingCatalogueFiles.Entry(label.key(),
                        ReportLabel.PAGE, label.area(), "report", label.maxLength(), label.shippedText())).toList());
    }

    @Test
    @DisplayName("every key is a report's, and no two labels share one")
    void keysAreReportsAndUnique() {
        assertThat(Arrays.stream(ReportLabel.values()).map(ReportLabel::key))
                .allMatch(key -> key.startsWith("reports."))
                .doesNotHaveDuplicates();
    }

    @Test
    @DisplayName("no two labels of the Standard template share their words, so an edit to one never rewords another")
    void templateLabelsAreDistinct() {
        assertThat(Arrays.stream(ReportLabel.values()).filter(ReportLabel::inStandardTemplate)
                .map(ReportLabel::shippedText)).doesNotHaveDuplicates();
    }

    @Test
    @DisplayName("every label fits its own limit as it ships")
    void everyLabelFitsItsLimit() {
        assertThat(ReportLabel.values()).allMatch(label -> label.shippedText().length() <= label.maxLength());
    }
}
