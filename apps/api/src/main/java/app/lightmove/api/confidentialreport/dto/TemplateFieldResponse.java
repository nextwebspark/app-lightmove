package app.lightmove.api.confidentialreport.dto;

/**
 * A field a part can be filled with: its key, its label, its shape, the repeat it belongs to, and whether sensitive.
 */
public record TemplateFieldResponse(String key, String label, String shape, String repeat, boolean sensitive) {}
