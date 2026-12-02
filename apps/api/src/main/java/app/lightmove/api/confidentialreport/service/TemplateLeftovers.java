package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.confidentialreport.constant.TemplateLeftoverReason;
import app.lightmove.api.confidentialreport.constant.TemplatePartKind;
import app.lightmove.api.confidentialreport.model.TemplateLeftover;
import app.lightmove.api.confidentialreport.model.TemplateMapping;
import app.lightmove.api.confidentialreport.model.TemplatePart;
import app.lightmove.api.core.docx.model.OutlineParagraph;
import app.lightmove.api.core.docx.service.DocxOutline;
import app.lightmove.api.core.text.service.ContactRedaction;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * The template's own example text that no part fills and nothing takes out, found again each time the copy is tagged:
 * an admin keeps or removes each before the template is published, so a sample consultant's phone or "Company Name"
 * never reaches a client unseen. What an admin decided stays with its paragraph.
 */
final class TemplateLeftovers {

    private static final int LONGEST_TEXT = 120;
    private static final Pattern SPACES = Pattern.compile("\\s+");
    private static final List<Pattern> PLACEHOLDERS = List.of(
            Pattern.compile("(?iU)(?<![\\p{L}\\p{N}])x{3,}(?![\\p{L}\\p{N}])"),
            Pattern.compile("(?<!\\d)0{2,}(?:\\s*[./,:–-]\\s*0{2,})*(?!\\d)"),
            Pattern.compile("(?iU)\\b(lorem ipsum|company name|candidate name|name o[df] (the )?candidate|job title"
                    + "|position title|school name|university name|first name|last name|firma)\\b"),
            Pattern.compile("(?:^\\s*|:\\s*)(?:…|\\.{3})"));

    private TemplateLeftovers() {
    }

    static List<TemplateLeftover> of(DocxOutline outline, TemplateMapping mapping) {
        if (mapping.taggedByHand() || mapping.standardTags()) {
            return List.of();
        }
        TemplateRanges ranges = TemplateRanges.of(outline);
        Set<String> accountedFor = accountedFor(mapping, ranges);
        Map<String, List<String>> filledWithin = new HashMap<>();
        mapping.parts().stream().filter(TemplatePart::fills).filter(part -> part.replace() != null)
                .forEach(part -> filledWithin.computeIfAbsent(part.paragraph(), id -> new ArrayList<>())
                        .add(part.replace()));
        Map<String, TemplateLeftover> earlier = mapping.leftovers().stream()
                .collect(Collectors.toMap(TemplateLeftover::paragraph, Function.identity(), (a, b) -> a));
        List<TemplateLeftover> found = new ArrayList<>();
        for (OutlineParagraph paragraph : outline.paragraphs()) {
            if (accountedFor.contains(paragraph.id())) {
                continue;
            }
            String left = paragraph.text();
            for (String filled : filledWithin.getOrDefault(paragraph.id(), List.of())) {
                left = left.replace(filled, " ");
            }
            TemplateLeftoverReason reason = reasonOf(left);
            if (reason != null) {
                TemplateLeftover before = earlier.get(paragraph.id());
                found.add(new TemplateLeftover(paragraph.id(), shown(paragraph.text()), reason,
                        before == null ? null : before.decision()));
            }
        }
        return found;
    }

    static @Nullable TemplateLeftoverReason reasonOf(String text) {
        if (!ContactRedaction.redact(text).equals(text)) {
            return TemplateLeftoverReason.CONTACT;
        }
        return PLACEHOLDERS.stream().anyMatch(pattern -> pattern.matcher(text).find())
                ? TemplateLeftoverReason.PLACEHOLDER : null;
    }

    /**
     * Paragraphs something else settles: filled whole, taken out with a layout, a part's drops or a repeat's examples,
     * the rating's rows, and a part kept or left out by the admin's word on it.
     */
    private static Set<String> accountedFor(TemplateMapping mapping, TemplateRanges ranges) {
        Set<String> settled = new HashSet<>(TemplateTagger.removedParagraphs(mapping.withLeftovers(List.of()), ranges));
        for (TemplatePart part : mapping.parts()) {
            boolean decidedOnItsOwn = part.kind() == TemplatePartKind.UNSUPPORTED
                    || part.kind() == TemplatePartKind.REMOVED;
            if ((part.fills() && part.replace() == null) || decidedOnItsOwn) {
                settled.add(part.paragraph());
            }
            settled.addAll(part.drops());
        }
        if (mapping.rating() != null) {
            settled.addAll(ranges.paragraphsOf(mapping.rating().from(), mapping.rating().to()));
        }
        return settled;
    }

    private static String shown(String text) {
        String flat = SPACES.matcher(ContactRedaction.redact(text)).replaceAll(" ").strip();
        return flat.length() <= LONGEST_TEXT ? flat : flat.substring(0, LONGEST_TEXT).strip() + "…";
    }
}
