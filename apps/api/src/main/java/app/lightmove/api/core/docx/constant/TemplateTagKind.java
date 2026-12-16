package app.lightmove.api.core.docx.constant;

/** What a {@code {{…}}} tag in a Word template asks for. */
public enum TemplateTagKind {

    /** {@code {{path}}}: the value as text. */
    VALUE,

    /** {@code {{#path}}}: what follows, once per item of a list, once for a value that is there, never for one that is not. */
    SECTION,

    /** {@code {{^path}}}: what follows, only where the value is not there. */
    INVERTED,

    /** {@code {{/path}}}: the end of the section or inverted section opened on the same path. */
    CLOSE,

    /** {@code {{@path}}}: the picture in the same paragraph, replaced by the image, or removed where there is none. */
    IMAGE
}
