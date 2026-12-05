package app.lightmove.api.confidentialreport.service;

import static app.lightmove.api.confidentialreport.service.NullSafe.orEmpty;
import static app.lightmove.api.confidentialreport.service.NullSafe.withoutNulls;
import static app.lightmove.api.core.text.service.SuppliedText.blankToNull;

import app.lightmove.api.common.constant.ApiValueEnum;
import app.lightmove.api.confidentialreport.constant.DraftFieldKey;
import app.lightmove.api.confidentialreport.constant.ReportSource;
import app.lightmove.api.confidentialreport.constant.ReportTemplateField;
import app.lightmove.api.confidentialreport.dto.ConfidentialReportDraftRequest;
import app.lightmove.api.confidentialreport.dto.DraftEntryEdit;
import app.lightmove.api.confidentialreport.dto.DraftFieldEdit;
import app.lightmove.api.confidentialreport.dto.DraftWrittenPartEdit;
import app.lightmove.api.confidentialreport.model.DraftEntry;
import app.lightmove.api.confidentialreport.model.DraftField;
import app.lightmove.api.confidentialreport.model.DraftWrittenPart;
import app.lightmove.api.confidentialreport.model.ReportDraft;
import app.lightmove.api.confidentialreport.model.WrittenPlace;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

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
                edits.career() == null ? stored.career()
                        : entries(stored.career(), edits.career(), ReportTemplateField.CAREER, stored.places()),
                edits.education() == null ? stored.education()
                        : entries(stored.education(), edits.education(), ReportTemplateField.EDUCATION,
                                stored.places()),
                edits.training() == null ? stored.training()
                        : entries(stored.training(), edits.training(), ReportTemplateField.TRAINING, stored.places()),
                stored.notices(),
                edits.attachments() == null ? stored.attachments()
                        : withoutNulls(edits.attachments()).stream().distinct().toList(),
                written(stored.written(), edits.written()), stored.places());
    }

    /** Each part the panel sent, found by tag and role, says what it was given; one left out keeps its words. */
    private static List<DraftWrittenPart> written(List<DraftWrittenPart> stored, List<DraftWrittenPartEdit> edits) {
        if (edits == null) {
            return stored;
        }
        return stored.stream()
                .map(part -> withoutNulls(edits).stream()
                        .filter(edit -> part.tag().equals(edit.tag()) && Objects.equals(part.role(), edit.role()))
                        .findFirst()
                        .map(edit -> part.writtenAs(edit.value()))
                        .orElse(part))
                .toList();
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

    /**
     * An entry sent back unchanged keeps its source; a changed one is the researcher's. Its written parts follow the
     * entry, never its place in the list: those of the entry sent back as it was, or of the one under the same heading
     * whose lines changed, each role's with its role; a new entry's wait to be written. Each takes what the panel sent.
     */
    private static List<DraftEntry> entries(List<DraftEntry> stored, List<DraftEntryEdit> edits,
                                            ReportTemplateField per, List<WrittenPlace> places) {
        List<DraftEntryEdit> sent = edits.stream().filter(Objects::nonNull)
                .filter(edit -> blankToNull(edit.title()) != null || blankToNull(edit.text()) != null)
                .toList();
        Integer[] same = new Integer[sent.size()];
        Set<Integer> used = new HashSet<>();
        for (int at = 0; at < sent.size(); at++) {
            DraftEntryEdit edit = sent.get(at);
            same[at] = unused(stored, used, each -> Objects.equals(each.title(), orEmpty(edit.title()))
                    && Objects.equals(orEmpty(each.text()), orEmpty(edit.text())));
        }
        Integer[] renamed = new Integer[sent.size()];
        for (int at = 0; at < sent.size(); at++) {
            DraftEntryEdit edit = sent.get(at);
            if (same[at] == null) {
                renamed[at] = unused(stored, used, each -> Objects.equals(each.title(), orEmpty(edit.title())));
            }
        }
        List<DraftEntry> kept = new ArrayList<>();
        for (int at = 0; at < sent.size(); at++) {
            DraftEntryEdit edit = sent.get(at);
            DraftEntry entry;
            if (same[at] != null) {
                entry = stored.get(same[at]);
            } else {
                DraftEntry changed = new DraftEntry(orEmpty(edit.title()), orEmpty(edit.text()), ReportSource.YOU,
                        List.of());
                entry = changed.withWritten(TemplateWrittenParts.entryParts(changed,
                        renamed[at] == null ? null : stored.get(renamed[at]), per, places));
            }
            kept.add(entry.withWritten(written(entry.written(), edit.written())));
        }
        return kept;
    }

    private static @Nullable Integer unused(List<DraftEntry> stored, Set<Integer> used, Predicate<DraftEntry> match) {
        for (int at = 0; at < stored.size(); at++) {
            if (!used.contains(at) && match.test(stored.get(at))) {
                used.add(at);
                return at;
            }
        }
        return null;
    }
}
