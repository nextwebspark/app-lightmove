package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.confidentialreport.constant.ReportTemplateField;
import app.lightmove.api.core.docx.model.OutlineParagraph;
import app.lightmove.api.core.docx.model.OutlineRow;
import app.lightmove.api.core.text.service.ContactRedaction;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * An uploaded template as the model reads it: one line per paragraph, its id, what it is and its text cut short,
 * contacts taken out; and the fields it can be filled with.
 */
final class TemplateOutlineText {

    static final int LONGEST_PARAGRAPH = 240;
    static final int LONGEST_OUTLINE = 60_000;
    private static final Pattern SPACES = Pattern.compile("\\s+");

    private TemplateOutlineText() {
    }

    static String of(List<OutlineParagraph> paragraphs, List<OutlineRow> rows) {
        Map<String, List<OutlineRow>> rowsByTable = rows.stream()
                .collect(Collectors.groupingBy(OutlineRow::table, LinkedHashMap::new, Collectors.toList()));
        Map<String, Integer> cellsOf = rows.stream()
                .collect(Collectors.toMap(OutlineRow::id, OutlineRow::cells, (first, later) -> first));
        Set<String> named = new HashSet<>();
        StringBuilder text = new StringBuilder();
        for (OutlineParagraph paragraph : paragraphs) {
            if (paragraph.row() != null) {
                String table = paragraph.row().substring(0, paragraph.row().lastIndexOf(".r"));
                if (named.add(table)) {
                    List<OutlineRow> tableRows = rowsByTable.getOrDefault(table, List.of());
                    int cells = tableRows.stream().mapToInt(OutlineRow::cells).max().orElse(0);
                    text.append("[table ").append(table).append(": ").append(tableRows.size()).append(" rows × ")
                            .append(cells).append(" cells]\n");
                }
            }
            text.append(paragraph.id());
            List<String> about = new ArrayList<>();
            if (paragraph.style() != null) {
                about.add(paragraph.style());
            }
            if (paragraph.listItem()) {
                about.add("list");
            }
            if (paragraph.picture()) {
                about.add("picture");
            }
            if (paragraph.textBox()) {
                about.add("text box");
            }
            if (paragraph.row() != null) {
                about.add("row " + paragraph.row() + " cell " + paragraph.cell() + " of "
                        + cellsOf.getOrDefault(paragraph.row(), paragraph.cell()));
            }
            if (!about.isEmpty()) {
                text.append(" [").append(String.join(", ", about)).append(']');
            }
            text.append(' ').append(shown(paragraph.text())).append('\n');
        }
        return text.toString();
    }

    /** Every field, one a line, as THE FIELDS lists them. */
    static String fields() {
        return Arrays.stream(ReportTemplateField.values())
                .map(field -> "- " + field.value() + " — " + field.label() + " — "
                        + field.shape().value()
                        + (field.repeat() == null ? "" : "; under " + field.repeat().value())
                        + (field.sensitive() ? "; never written by the AI" : ""))
                .collect(Collectors.joining("\n"));
    }

    private static String shown(String text) {
        String flat = SPACES.matcher(ContactRedaction.redact(text)).replaceAll(" ").strip();
        if (flat.isEmpty()) {
            return "(empty)";
        }
        return flat.length() <= LONGEST_PARAGRAPH ? flat : flat.substring(0, LONGEST_PARAGRAPH).strip() + "…";
    }
}
