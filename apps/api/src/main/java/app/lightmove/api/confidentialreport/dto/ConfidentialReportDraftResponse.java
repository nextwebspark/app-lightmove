package app.lightmove.api.confidentialreport.dto;

import app.lightmove.api.common.constant.ApiValueEnum;
import app.lightmove.api.confidentialreport.model.ReportDraft;
import java.util.List;

/** The review panel's values, with how many wait to be picked ({@code unsettled}) and how many are blank. */
public record ConfidentialReportDraftResponse(List<DraftFieldResponse> fields, List<DraftEntryResponse> career,
                                              List<DraftEntryResponse> education, List<DraftEntryResponse> training,
                                              List<String> notices, long unsettled, long empty) {

    static ConfidentialReportDraftResponse of(ReportDraft draft) {
        return new ConfidentialReportDraftResponse(
                draft.fields().stream().map(DraftFieldResponse::of).toList(),
                draft.career().stream().map(DraftEntryResponse::of).toList(),
                draft.education().stream().map(DraftEntryResponse::of).toList(),
                draft.training().stream().map(DraftEntryResponse::of).toList(),
                draft.notices().stream().sorted().map(ApiValueEnum::value).toList(),
                draft.unsettledCount(), draft.emptyCount());
    }
}
