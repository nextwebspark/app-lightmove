package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.confidentialreport.model.ConfidentialReport;
import app.lightmove.api.confidentialreport.model.ReportBranding;
import app.lightmove.api.core.docx.model.DocxProperties;
import app.lightmove.api.core.docx.model.DocxRendering;
import app.lightmove.api.core.docx.service.DocxTemplateRenderer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/** A report laid out in the Standard template, in a workspace's branding, as a Word file. */
@Slf4j
@Service
@RequiredArgsConstructor
public class StandardReportRenderer {

    private final StandardReportTemplate template;
    private final DocxTemplateRenderer renderer;
    private final ReportLabels labels;

    public byte[] render(ConfidentialReport report, ReportBranding branding) {
        DocxRendering rendering = renderer.render(template.branded(branding.accentColour()),
                StandardReportFields.of(report, branding, labels),
                propertiesOf(report, branding));
        if (!rendering.unresolvedPaths().isEmpty()) {
            log.warn("The Standard report template named fields the report did not fill: {}",
                    rendering.unresolvedPaths());
        }
        return rendering.content();
    }

    /** What a report says about itself in File › Properties, whichever template draws it. */
    static DocxProperties propertiesOf(ConfidentialReport report, ReportBranding branding) {
        return new DocxProperties("Confidential report: " + report.candidateName(), report.position().title(),
                report.consultant().name(), branding.firmName());
    }
}
