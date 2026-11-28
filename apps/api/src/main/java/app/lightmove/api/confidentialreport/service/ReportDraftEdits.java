package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.common.constant.ApiValueEnum;
import app.lightmove.api.confidentialreport.constant.DraftFieldKey;
import app.lightmove.api.confidentialreport.constant.ReportSource;
import app.lightmove.api.confidentialreport.dto.ConfidentialReportDraftRequest;
import app.lightmove.api.confidentialreport.dto.DraftEntryEdit;
import app.lightmove.api.confidentialreport.dto.DraftFieldEdit;
import app.lightmove.api.confidentialreport.model.DraftEntry;
import app.lightmove.api.confidentialreport.model.DraftField;
import app.lightmove.api.confidentialreport.model.ReportDraft;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The review panel's edits laid over a stored draft. A value sent back as the draft had it keeps its source and
 * evidence; a changed one becomes the researcher's; a pick takes that alternative's. Entries are replaced whole, each
 * one sent back unchanged keeping where it came from.
 */
final class ReportDraftEdits {

    private ReportDraftEdits() {
    }

    static ReportDraft apply(ReportDraft stored, ConfidentialReportDraftRequest edits) {
        Map<DraftFieldKey, DraftFieldEdit> byKey = new EnumMap<>(DraftFieldKey.class);
        for (DraftFieldEdit edit : orEmpty(edits.fields())) {
            DraftFieldKey key = ApiValueEnum.require(DraftFieldKey.class, edit.key(), "report field");
            byKey.put(key, edit);
        }
        List<DraftField> fields = stored.fields().stream()
                .map(field -> byKey.containsKey(field.key()) ? edited(field, byKey.get(field.key())) : field)
                .toList();
        return new ReportDraft(fields,
                edits.career() == null ? stored.career() : entries(stored.career(), edits.career()),
                edits.education() == null ? stored.education() : entries(stored.education(), edits.education()),
                edits.training() == null ? stored.training() : entries(stored.training(), edits.training()),
                stored.notices());
    }

    private static DraftField edited(DraftField field, DraftFieldEdit edit) {
        if (edit.picked() != null) {
            if (edit.picked() >= field.alternatives().size()) {
                throw ApiException.withField(ErrorCode.VALIDATION_FAILED, "picked", "Pick one of the values shown");
            }
            return field.picked(edit.picked());
        }
        String value = blankToNull(edit.value());
        if (Objects.equals(value, field.value()) && (field.settled() || value == null)) {
            return field;
        }
        return field.writtenAs(value);
    }

    private static List<DraftEntry> entries(List<DraftEntry> stored, List<DraftEntryEdit> edits) {
        return edits.stream().filter(Objects::nonNull)
                .filter(edit -> blankToNull(edit.title()) != null || blankToNull(edit.text()) != null)
                .map(edit -> stored.stream()
                        .filter(entry -> Objects.equals(entry.title(), strip(edit.title()))
                                && Objects.equals(strip(entry.text()), strip(edit.text())))
                        .findFirst()
                        .orElseGet(() -> new DraftEntry(strip(edit.title()), strip(edit.text()), ReportSource.YOU,
                                List.of())))
                .toList();
    }

    private static <T> List<T> orEmpty(List<T> values) {
        return values == null ? List.of() : values;
    }

    private static String strip(String text) {
        return text == null ? "" : text.strip();
    }

    private static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }
}
