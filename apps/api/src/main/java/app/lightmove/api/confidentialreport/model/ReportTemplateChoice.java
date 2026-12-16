package app.lightmove.api.confidentialreport.model;

import app.lightmove.api.confidentialreport.constant.ReportTemplateKind;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** The template a report is started in: Standard, or the version of an uploaded one, pinned for its draft. */
public record ReportTemplateChoice(ReportTemplateKind kind, @Nullable UUID versionId) {

    public static final ReportTemplateChoice STANDARD = new ReportTemplateChoice(ReportTemplateKind.STANDARD, null);

    public static ReportTemplateChoice uploaded(UUID versionId) {
        return new ReportTemplateChoice(ReportTemplateKind.UPLOADED, versionId);
    }
}
