package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.confidentialreport.constant.ReportLabel;
import app.lightmove.api.core.wording.service.Wording;
import app.lightmove.api.core.wording.service.WordingCatalogue;
import java.util.Arrays;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.stereotype.Component;

/** Report labels through the live wording release, read as each report is drawn. */
@Component
@RequiredArgsConstructor
public class ServedReportLabels implements ReportLabels, SmartInitializingSingleton {

    private final Wording wording;
    private final WordingCatalogue catalogue;

    @Override
    public String template(ReportLabel label) {
        return wording.text(label.key());
    }

    /** Refuses to boot rather than fail a report when it is drawn: every label must be catalogued. */
    @Override
    public void afterSingletonsInstantiated() {
        List<String> missing = catalogue.missing(Arrays.stream(ReportLabel.values()).map(ReportLabel::key).toList());
        if (!missing.isEmpty()) {
            throw new IllegalStateException("Report labels missing from wording/report.catalogue.json, regenerate "
                    + "it (UPDATE_WORDING_CATALOGUE=1): " + String.join(", ", missing));
        }
    }
}
