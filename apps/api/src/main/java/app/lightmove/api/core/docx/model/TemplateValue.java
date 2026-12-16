package app.lightmove.api.core.docx.model;

/**
 * A value a Word template is filled from. Text is inserted as plain text, never read as a tag, so a CV containing
 * {@code {{…}}} prints those characters.
 */
public sealed interface TemplateValue permits TemplateText, TemplateFields, TemplateItems, TemplateImage, TemplateFlag {

    /** Whether a section shows: present text, a true flag, a non-empty list, any fields or image. */
    boolean isPresent();
}
