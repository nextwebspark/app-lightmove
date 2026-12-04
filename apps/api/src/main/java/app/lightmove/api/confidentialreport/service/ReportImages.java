package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.core.docx.model.TemplateImage;
import app.lightmove.api.core.storage.model.EncodedImage;

/** One conversion of a stored picture into a template's image, for the Standard template and an uploaded one alike. */
final class ReportImages {

    private ReportImages() {
    }

    static TemplateImage templateImageOf(EncodedImage picture) {
        return new TemplateImage(picture.content(), picture.contentType(), picture.width(), picture.height());
    }
}
