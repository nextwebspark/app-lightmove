package app.lightmove.api.confidentialreport.service;

import static org.assertj.core.api.Assertions.assertThat;

import app.lightmove.api.confidentialreport.constant.ReportTemplateField;
import app.lightmove.api.confidentialreport.model.TemplateMapping;
import app.lightmove.api.core.docx.model.TemplateFields;
import app.lightmove.api.core.docx.model.TemplateItems;
import app.lightmove.api.core.docx.model.TemplateValue;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** The preview's candidate fills every field a template can name, so a preview never shows a part empty by mistake. */
class TemplateReportFieldsTest {

    private static final List<ReportTemplateField> LEFT_EMPTY = List.of(ReportTemplateField.FIRM_LOGO,
            ReportTemplateField.CANDIDATE_PHOTO, ReportTemplateField.CUSTOM);

    @Test
    void everyFieldButTheSensitiveOnesAndThePicturesHasAValue() {
        TemplateFields probe = TemplateReportFields.probe(new TemplateMapping("en", List.of(), List.of(), List.of(),
                List.of(), null, false, false), Map.of());

        Arrays.stream(ReportTemplateField.values())
                .filter(field -> !field.sensitive() && !LEFT_EMPTY.contains(field))
                .forEach(field -> assertThat(valueOf(probe, field)).as(field.value()).isPresent());
    }

    @Test
    void anEmployerCarriesItsLatestTitleAndTheCandidateWhenTheyAreFree() {
        TemplateFields probe = TemplateReportFields.probe(new TemplateMapping("en", List.of(), List.of(), List.of(),
                List.of(), null, false, false), Map.of());

        assertThat(valueOf(probe, ReportTemplateField.EMPLOYER_TITLE)).isEqualTo(valueOf(probe,
                ReportTemplateField.ROLE_TITLE));
        assertThat(valueOf(probe, ReportTemplateField.CANDIDATE_AVAILABLE_FROM).map(Object::toString).orElseThrow())
                .contains("January 2027");
    }

    @Test
    void aContactLineIsToldApartByShapeSoAPhoneOnlyContactIsNeverTheEmail() {
        assertThat(TemplateReportFields.emailIn("+44 7700 900123")).isNull();
        assertThat(TemplateReportFields.phoneIn("+44 7700 900123")).isEqualTo("+44 7700 900123");
        assertThat(TemplateReportFields.emailIn("+44 7700 900123 · alex@example.com")).isEqualTo("alex@example.com");
        assertThat(TemplateReportFields.phoneIn("alex@example.com · +44 7700 900123")).isEqualTo("+44 7700 900123");
        assertThat(TemplateReportFields.phoneIn("alex@example.com")).isNull();
        assertThat(TemplateReportFields.emailIn(null)).isNull();
    }

    /** A field inside repeats is read in the first item of each, as a tag inside them is drawn. */
    private static Optional<TemplateValue> valueOf(TemplateFields probe, ReportTemplateField field) {
        Deque<ReportTemplateField> chain = new ArrayDeque<>();
        for (ReportTemplateField at = field; at != null; at = at.repeat()) {
            chain.push(at);
        }
        TemplateValue scope = probe;
        while (!chain.isEmpty()) {
            ReportTemplateField step = chain.pop();
            Optional<TemplateValue> value = lookup(scope, step.repeat() == null ? step.value() : step.tag());
            if (value.isEmpty() || chain.isEmpty()) {
                return value.filter(found -> !(found instanceof TemplateItems items) || !items.items().isEmpty());
            }
            if (!(value.get() instanceof TemplateItems items) || items.items().isEmpty()) {
                return Optional.empty();
            }
            scope = items.items().getFirst();
        }
        return Optional.empty();
    }

    private static Optional<TemplateValue> lookup(TemplateValue scope, String path) {
        TemplateValue at = scope;
        for (String name : path.split("\\.")) {
            if (!(at instanceof TemplateFields fields) || fields.field(name).isEmpty()) {
                return Optional.empty();
            }
            at = fields.field(name).get();
        }
        return Optional.of(at);
    }
}
