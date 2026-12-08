package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.confidentialreport.model.ReportTemplateVersion;
import app.lightmove.api.core.docx.model.DocxProperties;
import app.lightmove.api.core.docx.model.TemplateFields;
import app.lightmove.api.core.docx.model.TemplateSyntaxException;
import app.lightmove.api.core.docx.service.DocxTemplateRenderer;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** A published template's tagged file, drawn: a tag it can no longer draw is the template's to fix, not a 500. */
@Component
@RequiredArgsConstructor
class UploadedTemplateDrawer {

    private final ReportTemplateFiles files;
    private final DocxTemplateRenderer renderer;

    byte[] drawn(ReportTemplateVersion version, TemplateFields fields, DocxProperties properties) {
        byte[] tagged = files.read(version.getTaggedStorageKey());
        try {
            return renderer.render(tagged, fields, properties).content();
        } catch (TemplateSyntaxException broken) {
            throw new ApiException(ErrorCode.CONFIDENTIAL_REPORT_TEMPLATE_BROKEN, broken.getMessage());
        }
    }
}
