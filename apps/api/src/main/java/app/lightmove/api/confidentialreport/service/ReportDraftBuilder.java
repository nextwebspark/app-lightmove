package app.lightmove.api.confidentialreport.service;

import static app.lightmove.api.confidentialreport.service.NullSafe.joined;
import static app.lightmove.api.confidentialreport.service.NullSafe.withoutNulls;

import app.lightmove.api.candidate.constant.BackgroundField;
import app.lightmove.api.candidate.constant.Mobility;
import app.lightmove.api.candidate.constant.ScorecardStatus;
import app.lightmove.api.candidate.dto.CandidateCompensationDto;
import app.lightmove.api.candidate.dto.CandidateResponse;
import app.lightmove.api.candidate.dto.MoveExpectationsDto;
import app.lightmove.api.candidate.dto.ScorecardReportDto;
import app.lightmove.api.common.constant.ApiValueEnum;
import app.lightmove.api.confidentialreport.constant.DraftFieldKey;
import app.lightmove.api.confidentialreport.constant.DraftNotice;
import app.lightmove.api.confidentialreport.constant.NarrativePart;
import app.lightmove.api.confidentialreport.constant.ReportSource;
import app.lightmove.api.confidentialreport.model.CvFacts;
import app.lightmove.api.confidentialreport.model.CvLanguage;
import app.lightmove.api.confidentialreport.model.CvRole;
import app.lightmove.api.confidentialreport.model.DraftAlternative;
import app.lightmove.api.confidentialreport.model.DraftEvidence;
import app.lightmove.api.confidentialreport.model.DraftField;
import app.lightmove.api.confidentialreport.model.ReportDraft;
import app.lightmove.api.confidentialreport.model.ReportNarrative;
import app.lightmove.api.confidentialreport.model.ReportSources;
import app.lightmove.api.confidentialreport.model.WrittenPart;
import app.lightmove.api.notetaker.constant.CallSuggestionKind;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.util.StringUtils;

/**
 * Merges a report's sources into its draft, each kind of value in its own order (docs/confidential-reports.md); the
 * contact is {@link DraftContact}'s, a call's words {@link CallEvidence}'s, the career {@link DraftCareer}'s.
 */
final class ReportDraftBuilder {

    private static final String FROM_ASSESSMENT = "Assessment report";
    private static final String SEPARATOR = " · ";

    private ReportDraftBuilder() {
    }

    /** The evaluation parts nobody wrote: not in the assessment's report, nor (for motivation) said in a call. */
    static Set<NarrativePart> partsToWrite(ReportSources sources) {
        if (!sources.aiAllowed()) {
            return EnumSet.noneOf(NarrativePart.class);
        }
        Set<NarrativePart> wanted = EnumSet.noneOf(NarrativePart.class);
        for (NarrativePart part : NarrativePart.values()) {
            boolean written = StringUtils.hasText(assessed(sources, part)) || (part == NarrativePart.MOTIVATION
                    && CallEvidence.newest(sources.callSuggestions(), CallSuggestionKind.MOTIVATION).isPresent());
            if (!written) {
                wanted.add(part);
            }
        }
        return wanted;
    }

    static ReportDraft build(ReportSources sources, CvFacts cv, ReportNarrative narrative) {
        CandidateResponse candidate = sources.candidate();
        boolean staleCv = sources.hasCv() && isOutOfDate(cv, candidate);
        List<DraftField> fields = List.of(
                DraftField.of(DraftFieldKey.POSITION_TITLE, sources.position().title(), ReportSource.POSITION),
                DraftField.of(DraftFieldKey.CLIENT, sources.position().clientName(), ReportSource.POSITION),
                DraftField.of(DraftFieldKey.CANDIDATE_NAME, candidate.fullName(), ReportSource.RECORD),
                currentRoleOf(candidate, cv.currentRole(), staleCv),
                locationOf(sources),
                nationalityOf(candidate),
                DraftField.of(DraftFieldKey.CONTACT, DraftContact.of(candidate.contacts()), ReportSource.RECORD),
                languagesOf(candidate, cv.languages()),
                noticeOf(sources),
                DraftField.of(DraftFieldKey.AVAILABLE_FROM, expectationsOf(candidate).availableFrom(),
                        ReportSource.RECORD),
                mobilityOf(sources),
                evaluationOf(sources, narrative, NarrativePart.SUMMARY),
                evaluationOf(sources, narrative, NarrativePart.BRINGS),
                evaluationOf(sources, narrative, NarrativePart.WORKING_STYLE),
                evaluationOf(sources, narrative, NarrativePart.MOTIVATION));
        return new ReportDraft(fields, DraftCareer.careerOf(candidate, cv), DraftCareer.educationOf(candidate, cv),
                DraftCareer.trainingOf(cv), noticesOf(sources, staleCv), List.of());
    }

    private static Set<DraftNotice> noticesOf(ReportSources sources, boolean staleCv) {
        Set<DraftNotice> notices = EnumSet.noneOf(DraftNotice.class);
        if (!sources.hasCv()) {
            notices.add(DraftNotice.NO_CV);
        }
        if (staleCv) {
            notices.add(DraftNotice.CV_MAY_BE_OUT_OF_DATE);
        }
        if (!sources.aiAllowed()) {
            notices.add(DraftNotice.AI_OFF);
        }
        if (sources.assessment() != null && ScorecardStatus.DRAFT.value().equals(sources.assessment().status())
                && (sources.assessment().scoredCount() > 0 || hasWrittenReport(sources.assessment().report()))) {
            notices.add(DraftNotice.ASSESSMENT_DRAFT);
        }
        return notices;
    }

    /**
     * The CV read roles but none it holds now, or holds one at another employer, while the record has the person in a
     * role: the record has moved on since the CV was written.
     */
    static boolean isOutOfDate(CvFacts cv, CandidateResponse candidate) {
        if (!StringUtils.hasText(candidate.title()) || cv.employers().isEmpty()) {
            return false;
        }
        if (cv.currentRole() == null) {
            return true;
        }
        String cvCompany = VerbatimText.normalised(cv.currentRole().company());
        String recordCompany = VerbatimText.normalised(candidate.companyName());
        return !cvCompany.isEmpty() && !recordCompany.isEmpty() && !cvCompany.contains(recordCompany)
                && !recordCompany.contains(cvCompany);
    }

    private static DraftField currentRoleOf(CandidateResponse candidate, CvRole fromCv, boolean staleCv) {
        String onRecord = joined(", ", candidate.title(), candidate.companyName());
        if (fromCv != null && (!staleCv || onRecord == null)) {
            return DraftField.evidenced(DraftFieldKey.CURRENT_ROLE, joined(", ", fromCv.title(), fromCv.company()),
                    ReportSource.CV, DraftEvidence.FROM_CV, List.of(DraftEvidence.fromCv(fromCv.snippet())));
        }
        return DraftField.of(DraftFieldKey.CURRENT_ROLE, onRecord, ReportSource.RECORD);
    }

    private static DraftField locationOf(ReportSources sources) {
        CandidateResponse candidate = sources.candidate();
        return recordOrCall(DraftFieldKey.LOCATION, joined(", ", candidate.locationCity(), candidate.locationCountry()),
                CallEvidence.newest(sources.callSuggestions(), CallSuggestionKind.LOCATION));
    }

    private static DraftField noticeOf(ReportSources sources) {
        CandidateCompensationDto pay = sources.candidate().compensation();
        return recordOrCall(DraftFieldKey.NOTICE_PERIOD, pay == null ? null : pay.noticePeriod(),
                CallEvidence.newest(sources.callSuggestions(), CallSuggestionKind.NOTICE_PERIOD));
    }

    /** The record's value; a call's where the record has none; both, unsettled, where they differ. */
    private static DraftField recordOrCall(DraftFieldKey key, String onRecord, Optional<CallEvidence> inCall) {
        if (inCall.isEmpty()) {
            return DraftField.of(key, onRecord, ReportSource.RECORD);
        }
        CallEvidence said = inCall.get();
        if (!StringUtils.hasText(onRecord)) {
            return said.asField(key);
        }
        if (VerbatimText.normalised(onRecord).equals(VerbatimText.normalised(said.value()))) {
            return DraftField.of(key, onRecord, ReportSource.RECORD);
        }
        return DraftField.disputed(key, List.of(
                new DraftAlternative(ReportSource.RECORD, "Record", onRecord.strip(), null), said.asAlternative()));
    }

    /** Only what the team recorded or confirmed: a nationality the model proposed and nobody changed is left out. */
    private static DraftField nationalityOf(CandidateResponse candidate) {
        Set<String> inferred = candidate.aiInferredFields() == null ? Set.of() : candidate.aiInferredFields();
        String nationality = inferred.contains(BackgroundField.NATIONALITY.key()) ? null : candidate.nationality();
        return DraftField.of(DraftFieldKey.NATIONALITY, nationality, ReportSource.RECORD);
    }

    private static DraftField languagesOf(CandidateResponse candidate, List<CvLanguage> fromCv) {
        if (!fromCv.isEmpty()) {
            String spoken = fromCv.stream()
                    .map(language -> StringUtils.hasText(language.level())
                            ? language.language() + " (" + language.level() + ")" : language.language())
                    .collect(Collectors.joining(SEPARATOR));
            return DraftField.evidenced(DraftFieldKey.LANGUAGES, spoken, ReportSource.CV, DraftEvidence.FROM_CV,
                    fromCv.stream().map(CvLanguage::snippet).distinct().map(DraftEvidence::fromCv).toList());
        }
        return DraftField.of(DraftFieldKey.LANGUAGES, withoutNulls(candidate.languages()).stream()
                .filter(StringUtils::hasText).map(String::strip).collect(Collectors.joining(SEPARATOR)),
                ReportSource.RECORD);
    }

    private static DraftField mobilityOf(ReportSources sources) {
        MoveExpectationsDto expectations = expectationsOf(sources.candidate());
        Mobility mobility = ApiValueEnum.fromValue(Mobility.class, expectations.mobility());
        String onRecord = mobility == null ? expectations.mobilityNote()
                : joined(" — ", mobility.label(), expectations.mobilityNote());
        if (StringUtils.hasText(onRecord)) {
            return DraftField.of(DraftFieldKey.MOBILITY, onRecord, ReportSource.RECORD);
        }
        return CallEvidence.newest(sources.callSuggestions(), CallSuggestionKind.OPEN_TO_RELOCATE)
                .map(said -> said.asField(DraftFieldKey.MOBILITY))
                .orElse(DraftField.of(DraftFieldKey.MOBILITY, null, ReportSource.RECORD));
    }

    private static DraftField evaluationOf(ReportSources sources, ReportNarrative narrative, NarrativePart part) {
        DraftFieldKey key = keyOf(part);
        String assessed = assessed(sources, part);
        if (StringUtils.hasText(assessed)) {
            return DraftField.evidenced(key, assessed, ReportSource.ASSESSMENT, FROM_ASSESSMENT, List.of());
        }
        if (part == NarrativePart.MOTIVATION) {
            Optional<CallEvidence> said = CallEvidence.newest(sources.callSuggestions(), CallSuggestionKind.MOTIVATION);
            if (said.isPresent()) {
                return said.get().asField(key);
            }
        }
        Optional<WrittenPart> written = narrative.part(part);
        return written.map(text -> DraftField.evidenced(key, text.text(), ReportSource.AI, null, text.evidence()))
                .orElse(DraftField.of(key, null, ReportSource.NONE));
    }

    private static String assessed(ReportSources sources, NarrativePart part) {
        ScorecardReportDto report = sources.assessment() == null ? null : sources.assessment().report();
        if (report == null) {
            return null;
        }
        return switch (part) {
            case SUMMARY -> report.careerSummary();
            case BRINGS -> report.coreValue();
            case WORKING_STYLE -> report.workingStyle();
            case MOTIVATION -> report.motivation();
        };
    }

    private static DraftFieldKey keyOf(NarrativePart part) {
        return switch (part) {
            case SUMMARY -> DraftFieldKey.SUMMARY;
            case BRINGS -> DraftFieldKey.BRINGS;
            case WORKING_STYLE -> DraftFieldKey.WORKING_STYLE;
            case MOTIVATION -> DraftFieldKey.MOTIVATION;
        };
    }

    private static MoveExpectationsDto expectationsOf(CandidateResponse candidate) {
        CandidateCompensationDto pay = candidate.compensation();
        return pay == null || pay.expectations() == null
                ? new MoveExpectationsDto(null, null, null, null, null, null) : pay.expectations();
    }

    private static boolean hasWrittenReport(ScorecardReportDto report) {
        return report != null && Stream.of(report.careerSummary(), report.coreValue(), report.concerns(),
                report.workingStyle(), report.motivation()).anyMatch(StringUtils::hasText);
    }
}
