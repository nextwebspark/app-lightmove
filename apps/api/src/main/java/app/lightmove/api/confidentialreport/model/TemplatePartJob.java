package app.lightmove.api.confidentialreport.model;

import org.jspecify.annotations.Nullable;

/**
 * One part of a firm's template to write: its label, the instruction the firm gave it, and, for a part repeated per
 * employer, role, school or course, the item it is written for.
 */
public record TemplatePartJob(String id, String label, String instruction, @Nullable String forItem) {}
