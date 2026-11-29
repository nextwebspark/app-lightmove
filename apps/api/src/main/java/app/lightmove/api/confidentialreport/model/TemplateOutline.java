package app.lightmove.api.confidentialreport.model;

import app.lightmove.api.core.docx.model.OutlineParagraph;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Where each paragraph of a template's file comes, kept beside what reading it found, so the review page places a
 * part, a repeat or a choice in its section without opening the file: the paragraph ids in reading order, and each
 * table row's first paragraph.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record TemplateOutline(List<String> paragraphs, Map<String, String> rowStarts) {

    public TemplateOutline {
        paragraphs = paragraphs == null ? List.of() : List.copyOf(paragraphs);
        rowStarts = rowStarts == null ? Map.of() : Map.copyOf(rowStarts);
    }

    public static TemplateOutline of(List<OutlineParagraph> outline) {
        Map<String, String> rowStarts = new LinkedHashMap<>();
        outline.stream().filter(paragraph -> paragraph.row() != null)
                .forEach(paragraph -> rowStarts.putIfAbsent(paragraph.row(), paragraph.id()));
        return new TemplateOutline(outline.stream().map(OutlineParagraph::id).toList(), rowStarts);
    }

    /** Where a paragraph, or a row's first paragraph, comes; -1 for one the file does not hold. */
    public int positionOf(String id) {
        return paragraphs.indexOf(rowStarts.getOrDefault(id, id));
    }
}
