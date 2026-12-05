package app.lightmove.api.confidentialreport.model;

import app.lightmove.api.confidentialreport.constant.ReportLogoKind;
import app.lightmove.api.core.storage.model.EncodedImage;
import java.util.Objects;

/** The logo a report is drawn with, as {@link ReportLogoKind} says, and its picture; none for {@code NONE}. */
public record ReportLogo(ReportLogoKind kind, EncodedImage image) {

    public static final ReportLogo NONE = new ReportLogo(ReportLogoKind.NONE, null);

    public ReportLogo {
        Objects.requireNonNull(kind, "kind");
        if ((kind == ReportLogoKind.NONE) != (image == null)) {
            throw new IllegalArgumentException("a " + kind + " logo " + (image == null ? "needs" : "takes no") + " picture");
        }
    }
}
