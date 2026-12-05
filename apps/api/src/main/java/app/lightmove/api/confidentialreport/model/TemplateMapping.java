package app.lightmove.api.confidentialreport.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;
import java.util.function.UnaryOperator;
import org.jspecify.annotations.Nullable;

/**
 * What reading an uploaded template found, as the review page edits it and its tagged copy is written from. {@code
 * standardTags} is a file whose tags are Standard's own: its starting point, changed in Word. {@code leftovers} is the
 * text no part fills that still reads like the template's example.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record TemplateMapping(String language, List<TemplateSection> sections, List<TemplatePart> parts,
                              List<TemplateRepeat> repeats, List<TemplateChoice> choices,
                              @Nullable TemplateRating rating, boolean taggedByHand, boolean standardTags,
                              List<TemplateLeftover> leftovers) {

    public TemplateMapping {
        sections = sections == null ? List.of() : List.copyOf(sections);
        parts = parts == null ? List.of() : List.copyOf(parts);
        repeats = repeats == null ? List.of() : List.copyOf(repeats);
        choices = choices == null ? List.of() : List.copyOf(choices);
        leftovers = leftovers == null ? List.of() : List.copyOf(leftovers);
    }

    public TemplateMapping(String language, List<TemplateSection> sections, List<TemplatePart> parts,
                           List<TemplateRepeat> repeats, List<TemplateChoice> choices,
                           @Nullable TemplateRating rating, boolean taggedByHand, boolean standardTags) {
        this(language, sections, parts, repeats, choices, rating, taggedByHand, standardTags, List.of());
    }

    /** What the admin still has to confirm or decide before the template can be published. */
    public long unconfirmed() {
        return parts.stream().filter(part -> !part.settled()).count()
                + repeats.stream().filter(repeat -> !repeat.settled()).count()
                + choices.stream().filter(choice -> !choice.sure() && !choice.confirmed()).count()
                + (rating != null && !rating.sure() && !rating.confirmed() ? 1 : 0)
                + leftovers.stream().filter(leftover -> leftover.decision() == null).count();
    }

    /** The parts filled with something, not kept as the template has them. */
    public long filled() {
        return parts.stream().filter(TemplatePart::fills).count();
    }

    public TemplateMapping withParts(UnaryOperator<List<TemplatePart>> change) {
        return new TemplateMapping(language, sections, change.apply(parts), repeats, choices, rating, taggedByHand,
                standardTags, leftovers);
    }

    public TemplateMapping withRepeats(List<TemplateRepeat> changed) {
        return new TemplateMapping(language, sections, parts, changed, choices, rating, taggedByHand, standardTags,
                leftovers);
    }

    public TemplateMapping withChoices(List<TemplateChoice> changed) {
        return new TemplateMapping(language, sections, parts, repeats, changed, rating, taggedByHand, standardTags,
                leftovers);
    }

    public TemplateMapping withRating(@Nullable TemplateRating changed) {
        return new TemplateMapping(language, sections, parts, repeats, choices, changed, taggedByHand, standardTags,
                leftovers);
    }

    public TemplateMapping withLeftovers(List<TemplateLeftover> changed) {
        return new TemplateMapping(language, sections, parts, repeats, choices, rating, taggedByHand, standardTags,
                changed);
    }

    /** Values only: the repeats and the rating dropped, for when the sections around the values cannot be drawn. */
    public TemplateMapping withoutSections(List<TemplatePart> changedParts) {
        return new TemplateMapping(language, sections, changedParts, List.of(), choices, null, taggedByHand,
                standardTags, leftovers);
    }
}
