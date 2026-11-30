package app.lightmove.api.confidentialreport.dto;

import app.lightmove.api.common.constant.ApiValueEnum;
import app.lightmove.api.confidentialreport.model.ReportDraft;
import java.util.List;
import java.util.UUID;

/**
 * The review panel's values, with how many wait to be picked ({@code unsettled}) and how many are blank, and the
 * person's documents ticked to follow the report in its PDF, in order.
 */
public record ConfidentialReportDraftResponse(List<DraftFieldResponse> fields, List<DraftEntryResponse> career,
                                              List<DraftEntryResponse> education, List<DraftEntryResponse> training,
                                              List<String> notices, long unsettled, long empty,
                                              List<UUID> attachments, List<DraftWrittenPartResponse> written) {

    static ConfidentialReportDraftResponse of(ReportDraft draft) {
        return new ConfidentialReportDraftResponse(
                draft.fields().stream().map(DraftFieldResponse::of).toList(),
                draft.career().stream().map(DraftEntryResponse::of).toList(),
                draft.education().stream().map(DraftEntryResponse::of).toList(),
                draft.training().stream().map(DraftEntryResponse::of).toList(),
                draft.notices().stream().sorted().map(ApiValueEnum::value).toList(),
                draft.unsettledCount(), draft.emptyCount(), draft.attachments(),
                draft.written().stream().map(DraftWrittenPartResponse::of).toList());
    }
}
