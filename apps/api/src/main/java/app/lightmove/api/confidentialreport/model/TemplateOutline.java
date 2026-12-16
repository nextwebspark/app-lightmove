package app.lightmove.api.confidentialreport.model;

import app.lightmove.api.core.docx.model.OutlineParagraph;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Where each paragraph of a template's file comes, kept beside its reading so the review page can place a part
 * without opening the file: the paragraph ids in reading order, each paragraph's table row, each row's first paragraph,
 * and the paragraphs holding a picture the renderer can replace.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record TemplateOutline(List<String> paragraphs, Map<String, String> rowStarts, Map<String, String> rowOf,
                              List<String> pictures) {

    public TemplateOutline {
        paragraphs = paragraphs == null ? List.of() : List.copyOf(paragraphs);
        rowStarts = rowStarts == null ? Map.of() : Map.copyOf(rowStarts);
        rowOf = rowOf == null ? Map.of() : Map.copyOf(rowOf);
        pictures = pictures == null ? List.of() : List.copyOf(pictures);
    }

    public static TemplateOutline of(List<OutlineParagraph> outline) {
        Map<String, String> rowStarts = new LinkedHashMap<>();
        Map<String, String> rowOf = new LinkedHashMap<>();
        outline.stream().filter(paragraph -> paragraph.row() != null).forEach(paragraph -> {
            rowStarts.putIfAbsent(paragraph.row(), paragraph.id());
            rowOf.put(paragraph.id(), paragraph.row());
        });
        return new TemplateOutline(outline.stream().map(OutlineParagraph::id).toList(), rowStarts, rowOf,
                outline.stream().filter(OutlineParagraph::picture).map(OutlineParagraph::id).toList());
    }

    /** Where a paragraph, or a row's first paragraph, comes; -1 for one the file does not hold. */
    public int positionOf(String id) {
        return paragraphs.indexOf(rowStarts.getOrDefault(id, id));
    }
}
