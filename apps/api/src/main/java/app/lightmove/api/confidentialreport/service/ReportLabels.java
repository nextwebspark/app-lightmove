package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.confidentialreport.constant.ReportLabel;
import app.lightmove.api.core.wording.service.WordingPlaceholders;
import java.util.Map;

/** A report's labels as they read now: the live wording release in the app, the shipped text in a unit test. */
public interface ReportLabels {

    String template(ReportLabel label);

    static ReportLabels shipped() {
        return ReportLabel::shippedText;
    }

    default String text(ReportLabel label) {
        return template(label);
    }

    default String text(ReportLabel label, Map<String, String> values) {
        return WordingPlaceholders.fill(template(label), values);
    }
}
