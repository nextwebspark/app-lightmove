package app.lightmove.api.confidentialreport.model;

import app.lightmove.api.confidentialreport.constant.ReportTemplateField;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.jspecify.annotations.Nullable;

/**
 * Where a firm's template asks for a written part: its tag, its label, and the repeat it is written once per (null at
 * the top of the report). A draft keeps the places it was written for, so a template changed since is noticed.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record WrittenPlace(String tag, String label, @Nullable ReportTemplateField per) {}
