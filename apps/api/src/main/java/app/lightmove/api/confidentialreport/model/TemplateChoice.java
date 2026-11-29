package app.lightmove.api.confidentialreport.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;

/**
 * A place an uploaded template offers two or more layouts for, joined by "or": each report keeps option {@code keep}
 * and the others are removed from the tagged copy.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record TemplateChoice(String id, List<ChoiceOption> options, int keep, boolean sure, boolean confirmed) {

    public TemplateChoice {
        options = options == null ? List.of() : List.copyOf(options);
    }

    public TemplateChoice keeping(int option) {
        return new TemplateChoice(id, options, option, sure, true);
    }

    /** One layout: its title and the paragraphs it runs over, first and last inclusive. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ChoiceOption(String title, String from, String to) {}
}
