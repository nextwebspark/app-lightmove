package app.lightmove.api.confidentialreport.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** One layout a template offers at a choice: its title and the paragraphs it runs over, first and last inclusive. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record TemplateChoiceOption(String title, String from, String to) {}
