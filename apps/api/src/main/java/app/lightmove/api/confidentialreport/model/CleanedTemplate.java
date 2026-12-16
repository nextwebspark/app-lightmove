package app.lightmove.api.confidentialreport.model;

import java.util.List;

/** An uploaded template as it is kept: its name, its cleaned bytes and their hash, and the fonts its PDF will match. */
public record CleanedTemplate(String fileName, byte[] content, String sha256, List<String> fontWarnings) {}
