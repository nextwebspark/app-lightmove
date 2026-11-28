package app.lightmove.api.core.docx.model;

import java.util.Objects;

/**
 * A picture for a {@code {{@path}}} tag, already decoded and written again by us: a PNG or a JPEG, with its size in
 * pixels, which is all the renderer needs to fit it inside the template's picture.
 */
public record TemplateImage(byte[] content, String contentType, int widthPx, int heightPx) implements TemplateValue {

    public TemplateImage {
        Objects.requireNonNull(content, "content");
        if (!"image/png".equals(contentType) && !"image/jpeg".equals(contentType)) {
            throw new IllegalArgumentException("a template image is a PNG or a JPEG, not " + contentType);
        }
        if (widthPx < 1 || heightPx < 1) {
            throw new IllegalArgumentException("a template image has a size");
        }
    }

    public String extension() {
        return "image/png".equals(contentType) ? "png" : "jpeg";
    }

    @Override
    public boolean isPresent() {
        return true;
    }
}
