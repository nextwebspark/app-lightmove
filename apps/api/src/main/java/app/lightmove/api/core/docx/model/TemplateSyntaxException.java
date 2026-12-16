package app.lightmove.api.core.docx.model;

/** A Word template whose tags do not nest, or sit where they cannot: the template is wrong, not the values. */
public class TemplateSyntaxException extends RuntimeException {

    public TemplateSyntaxException(String message) {
        super(message);
    }
}
