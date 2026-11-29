package app.lightmove.api.confidentialreport.service;

import static app.lightmove.api.confidentialreport.service.NullSafe.orEmpty;
import static app.lightmove.api.confidentialreport.service.NullSafe.withoutNulls;
import static app.lightmove.api.core.text.service.SuppliedText.blankToNull;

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
 * The review panel's edits laid over a stored draft: a value or entry sent back unchanged keeps its source, a changed
 * one becomes the researcher's, a pick takes that alternative's. Which attachments are the person's own is
 * {@link ReportAttachments}'s to say.
 */
final class ReportDraftEdits {

    /** The document's title and file name are made of these, held to the position's and the person's own limits. */
    private static final Map<DraftFieldKey, Integer> LONGEST = Map.of(
            DraftFieldKey.POSITION_TITLE, 160,
            DraftFieldKey.CANDIDATE_NAME, 200);

    private ReportDraftEdits() {
    }

    static ReportDraft apply(ReportDraft stored, ConfidentialReportDraftRequest edits) {
        Map<DraftFieldKey, DraftFieldEdit> byKey = new EnumMap<>(DraftFieldKey.class);
        for (DraftFieldEdit edit : withoutNulls(edits.fields())) {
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
                stored.notices(),
                edits.attachments() == null ? stored.attachments()
                        : withoutNulls(edits.attachments()).stream().distinct().toList());
    }

    private static DraftField edited(DraftField field, DraftFieldEdit edit) {
        if (edit.picked() != null) {
            if (edit.picked() >= field.alternatives().size()) {
                throw ApiException.withField(ErrorCode.VALIDATION_FAILED, "picked", "Pick one of the values shown");
            }
            return field.picked(edit.picked());
        }
        String value = blankToNull(edit.value());
        int longest = LONGEST.getOrDefault(field.key(), Integer.MAX_VALUE);
        if (value != null && value.length() > longest) {
            throw ApiException.withField(ErrorCode.VALIDATION_FAILED, field.key().value(),
                    "Keep it under " + longest + " characters");
        }
        if (Objects.equals(value, field.value()) && (field.settled() || value == null)) {
            return field;
        }
        return field.writtenAs(value);
    }

    private static List<DraftEntry> entries(List<DraftEntry> stored, List<DraftEntryEdit> edits) {
        return edits.stream().filter(Objects::nonNull)
                .filter(edit -> blankToNull(edit.title()) != null || blankToNull(edit.text()) != null)
                .map(edit -> stored.stream()
                        .filter(entry -> Objects.equals(entry.title(), orEmpty(edit.title()))
                                && Objects.equals(orEmpty(entry.text()), orEmpty(edit.text())))
                        .findFirst()
                        .orElseGet(() -> new DraftEntry(orEmpty(edit.title()), orEmpty(edit.text()), ReportSource.YOU,
                                List.of())))
                .toList();
    }
}
