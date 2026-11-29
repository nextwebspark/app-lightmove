package app.lightmove.api.core.docx.model;

/**
 * What a rendered document says about itself in File › Properties. Whatever the template carried there — its author,
 * its company, an earlier candidate's name in the keywords — is replaced or cleared.
 */
public record DocxProperties(String title, String subject, String author, String company) {

    public static final DocxProperties NONE = new DocxProperties("", "", "", "");
}
