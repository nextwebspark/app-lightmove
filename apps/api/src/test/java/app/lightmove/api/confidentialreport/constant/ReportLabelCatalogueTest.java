package app.lightmove.api.confidentialreport.constant;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/** {@code wording/report.catalogue.json} is written from {@link ReportLabel}, so the console lists a report's labels. */
class ReportLabelCatalogueTest {

    private static final Path CATALOGUE = Path.of("src/main/resources/wording/report.catalogue.json");
    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Test
    @DisplayName("the report catalogue matches ReportLabel (UPDATE_WORDING_CATALOGUE=1 rewrites it)")
    void catalogueMatchesTheReportLabels() throws IOException {
        String written = catalogueOf(ReportLabel.values());
        if (System.getenv("UPDATE_WORDING_CATALOGUE") != null) {
            Files.writeString(CATALOGUE, written);
        }
        assertThat(Files.readString(CATALOGUE)).isEqualTo(written);
    }

    @Test
    @DisplayName("every key is a report's, and no two labels share one")
    void keysAreReportsAndUnique() {
        assertThat(Arrays.stream(ReportLabel.values()).map(ReportLabel::key))
                .allMatch(key -> key.startsWith("reports."))
                .doesNotHaveDuplicates();
    }

    @Test
    @DisplayName("each detail row has its label")
    void everyDetailRowHasALabel() {
        assertThat(Arrays.stream(DraftFieldKey.values()).filter(ReportLabelCatalogueTest::isDetailRow)
                .map(ReportLabel::detailOf)).doesNotHaveDuplicates().hasSize(8);
    }

    private static boolean isDetailRow(DraftFieldKey field) {
        try {
            ReportLabel.detailOf(field);
            return true;
        } catch (IllegalArgumentException notARow) {
            return false;
        }
    }

    private static String catalogueOf(ReportLabel[] labels) {
        String entries = Arrays.stream(labels)
                .map(label -> """
                            {
                              "key": %s,
                              "page": %s,
                              "area": %s,
                              "kind": "report",
                              "text": %s
                            }""".formatted(quoted(label.key()), quoted(ReportLabel.PAGE), quoted(label.area()),
                        quoted(label.shippedText())).indent(4).stripTrailing())
                .collect(Collectors.joining(",\n"));
        return "{\n  \"entries\": [\n" + entries + "\n  ],\n  \"neverOnScreen\": []\n}\n";
    }

    private static String quoted(String text) {
        return JSON.writeValueAsString(text);
    }
}
