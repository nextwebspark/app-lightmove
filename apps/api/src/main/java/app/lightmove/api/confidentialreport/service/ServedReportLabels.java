package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.confidentialreport.constant.ReportLabel;
import app.lightmove.api.core.wording.service.Wording;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Report labels through the live wording release, read as each report is drawn. */
@Component
@RequiredArgsConstructor
public class ServedReportLabels implements ReportLabels {

    private final Wording wording;

    @Override
    public String template(ReportLabel label) {
        return wording.text(label.key());
    }
}
