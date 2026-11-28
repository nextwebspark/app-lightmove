package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.candidate.constant.BackgroundField;
import app.lightmove.api.candidate.constant.Mobility;
import app.lightmove.api.candidate.constant.ScorecardStatus;
import app.lightmove.api.candidate.dto.CandidateCareerEntryDto;
import app.lightmove.api.candidate.dto.CandidateCompensationDto;
import app.lightmove.api.candidate.dto.CandidateContactsDto;
import app.lightmove.api.candidate.dto.CandidateEducationEntryDto;
import app.lightmove.api.candidate.dto.CandidateEmailDto;
import app.lightmove.api.candidate.dto.CandidatePhoneDto;
import app.lightmove.api.candidate.dto.CandidateResponse;
import app.lightmove.api.candidate.dto.MoveExpectationsDto;
import app.lightmove.api.candidate.dto.ScorecardReportDto;
import app.lightmove.api.candidate.model.CandidateEmail;
import app.lightmove.api.common.constant.ApiValueEnum;
import app.lightmove.api.confidentialreport.constant.DraftFieldKey;
import app.lightmove.api.confidentialreport.constant.DraftNotice;
import app.lightmove.api.confidentialreport.constant.NarrativePart;
import app.lightmove.api.confidentialreport.constant.ReportSource;
import app.lightmove.api.confidentialreport.model.CvEmployer;
import app.lightmove.api.confidentialreport.model.CvEmployerRole;
import app.lightmove.api.confidentialreport.model.CvFacts;
import app.lightmove.api.confidentialreport.model.CvLanguage;
import app.lightmove.api.confidentialreport.model.CvRole;
import app.lightmove.api.confidentialreport.model.CvStudy;
import app.lightmove.api.confidentialreport.model.DraftAlternative;
import app.lightmove.api.confidentialreport.model.DraftEntry;
import app.lightmove.api.confidentialreport.model.DraftEvidence;
import app.lightmove.api.confidentialreport.model.DraftField;
import app.lightmove.api.confidentialreport.model.ReportDraft;
import app.lightmove.api.confidentialreport.model.ReportNarrative;
import app.lightmove.api.confidentialreport.model.ReportSources;
import app.lightmove.api.confidentialreport.model.WrittenPart;
import app.lightmove.api.notetaker.constant.CallSuggestionKind;
import app.lightmove.api.notetaker.model.PendingCallSuggestion;
import app.lightmove.api.notetaker.model.SuggestedValue;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Merges a report's sources into its draft, each kind of value by its own order. Career, education and languages: the
 * CV, then the record. Interview facts: the record, then a call nobody has applied yet — and where the two disagree,
 * both, for the researcher to pick. The evaluation: the Assessment tab's report, then a call, then what the model wrote.
 * No model call and no database here.
 */
final class ReportDraftBuilder {

    static final String FROM_CV = "CV";
    static final String FROM_ASSESSMENT = "Assessment report";
    private static final String SEPARATOR = " · ";
    private static final DateTimeFormatter CALL_DAY = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
            .withZone(ZoneOffset.UTC);

    private ReportDraftBuilder() {
    }

    /** The evaluation parts nobody wrote: not in the assessment's report, nor (for motivation) said in a call. */
    static Set<NarrativePart> partsToWrite(ReportSources sources) {
        if (!sources.aiAllowed()) {
            return EnumSet.noneOf(NarrativePart.class);
        }
        Set<NarrativePart> wanted = EnumSet.noneOf(NarrativePart.class);
        for (NarrativePart part : NarrativePart.values()) {
            boolean written = present(assessed(sources, part))
                    || (part == NarrativePart.MOTIVATION && newestCall(sources, CallSuggestionKind.MOTIVATION)
                            .isPresent());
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
                DraftField.of(DraftFieldKey.CONTACT, contactOf(candidate.contacts()), ReportSource.RECORD),
                languagesOf(candidate, cv.languages()),
                noticeOf(sources),
                DraftField.of(DraftFieldKey.AVAILABLE_FROM, expectationsOf(candidate).availableFrom(),
                        ReportSource.RECORD),
                mobilityOf(sources),
                evaluationOf(sources, narrative, NarrativePart.SUMMARY),
                evaluationOf(sources, narrative, NarrativePart.BRINGS),
                evaluationOf(sources, narrative, NarrativePart.WORKING_STYLE),
                evaluationOf(sources, narrative, NarrativePart.MOTIVATION));
        return new ReportDraft(fields, careerOf(candidate, cv), educationOf(candidate, cv), trainingOf(cv),
                noticesOf(sources, staleCv));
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
        if (!present(candidate.title()) || cv.employers().isEmpty()) {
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
                    ReportSource.CV, FROM_CV, List.of(new DraftEvidence(FROM_CV, fromCv.snippet())));
        }
        return DraftField.of(DraftFieldKey.CURRENT_ROLE, onRecord, ReportSource.RECORD);
    }

    private static DraftField locationOf(ReportSources sources) {
        CandidateResponse candidate = sources.candidate();
        String onRecord = joined(", ", candidate.locationCity(), candidate.locationCountry());
        Optional<PendingCallSuggestion> said = newestCall(sources, CallSuggestionKind.LOCATION);
        String inCall = said.map(PendingCallSuggestion::value)
                .map(value -> joined(", ", value.city(), value.country())).orElse(null);
        return recordOrCall(DraftFieldKey.LOCATION, onRecord, said.orElse(null), inCall);
    }

    private static DraftField noticeOf(ReportSources sources) {
        CandidateCompensationDto pay = sources.candidate().compensation();
        Optional<PendingCallSuggestion> said = newestCall(sources, CallSuggestionKind.NOTICE_PERIOD);
        return recordOrCall(DraftFieldKey.NOTICE_PERIOD, pay == null ? null : pay.noticePeriod(), said.orElse(null),
                said.map(PendingCallSuggestion::value).map(SuggestedValue::text).orElse(null));
    }

    /** The record's value; a call's where the record has none; both, unsettled, where they differ. */
    private static DraftField recordOrCall(DraftFieldKey key, String onRecord, PendingCallSuggestion call,
                                           String inCall) {
        if (!present(inCall)) {
            return DraftField.of(key, onRecord, ReportSource.RECORD);
        }
        if (!present(onRecord)) {
            return DraftField.evidenced(key, inCall, ReportSource.CALL, callLabel(call), callEvidence(call));
        }
        if (VerbatimText.normalised(onRecord).equals(VerbatimText.normalised(inCall))) {
            return DraftField.of(key, onRecord, ReportSource.RECORD);
        }
        return DraftField.disputed(key, List.of(
                new DraftAlternative(ReportSource.RECORD, "Record", onRecord.strip(), null),
                new DraftAlternative(ReportSource.CALL, callLabel(call), inCall.strip(), call.said())));
    }

    /** Only what the team recorded or confirmed: a nationality the model proposed and nobody changed is left out. */
    private static DraftField nationalityOf(CandidateResponse candidate) {
        Set<String> inferred = candidate.aiInferredFields() == null ? Set.of() : candidate.aiInferredFields();
        String nationality = inferred.contains(BackgroundField.NATIONALITY.key()) ? null : candidate.nationality();
        return DraftField.of(DraftFieldKey.NATIONALITY, nationality, ReportSource.RECORD);
    }

    /**
     * A personal email and a phone. Never a work address: the report goes to a prospective employer, and the current
     * one's mailbox is not where they should reach the candidate. An address of no known kind may be a work one.
     */
    static String contactOf(CandidateContactsDto contacts) {
        if (contacts == null) {
            return null;
        }
        String email = Optional.ofNullable(contacts.emails()).orElse(List.of()).stream()
                .filter(Objects::nonNull)
                .filter(candidate -> CandidateEmail.PERSONAL.equals(candidate.kind()) && present(candidate.address()))
                .sorted(Comparator.comparing(CandidateEmailDto::primary).reversed())
                .map(CandidateEmailDto::address)
                .findFirst().orElse(null);
        String phone = Optional.ofNullable(contacts.phones()).orElse(List.of()).stream()
                .filter(Objects::nonNull)
                .filter(candidate -> !CandidateEmail.WORK.equals(candidate.kind()))
                .sorted(Comparator.comparing(CandidatePhoneDto::primary).reversed())
                .map(candidate -> present(candidate.international()) ? candidate.international() : candidate.number())
                .filter(ReportDraftBuilder::present)
                .findFirst().orElse(null);
        return joined(SEPARATOR, email, phone);
    }

    private static DraftField languagesOf(CandidateResponse candidate, List<CvLanguage> fromCv) {
        if (!fromCv.isEmpty()) {
            String spoken = fromCv.stream()
                    .map(language -> present(language.level())
                            ? language.language() + " (" + language.level() + ")" : language.language())
                    .collect(Collectors.joining(SEPARATOR));
            return DraftField.evidenced(DraftFieldKey.LANGUAGES, spoken, ReportSource.CV, FROM_CV,
                    fromCv.stream().map(CvLanguage::snippet).distinct()
                            .map(snippet -> new DraftEvidence(FROM_CV, snippet)).toList());
        }
        List<String> onRecord = candidate.languages() == null ? List.of() : candidate.languages();
        return DraftField.of(DraftFieldKey.LANGUAGES, onRecord.stream().filter(ReportDraftBuilder::present)
                .map(String::strip).collect(Collectors.joining(SEPARATOR)), ReportSource.RECORD);
    }

    private static DraftField mobilityOf(ReportSources sources) {
        MoveExpectationsDto expectations = expectationsOf(sources.candidate());
        Mobility mobility = ApiValueEnum.fromValue(Mobility.class, expectations.mobility());
        String onRecord = mobility == null ? expectations.mobilityNote()
                : joined(" — ", mobility.label(), expectations.mobilityNote());
        if (present(onRecord)) {
            return DraftField.of(DraftFieldKey.MOBILITY, onRecord, ReportSource.RECORD);
        }
        return newestCall(sources, CallSuggestionKind.OPEN_TO_RELOCATE)
                .map(call -> DraftField.evidenced(DraftFieldKey.MOBILITY, call.value().text(), ReportSource.CALL,
                        callLabel(call), callEvidence(call)))
                .orElse(DraftField.of(DraftFieldKey.MOBILITY, null, ReportSource.RECORD));
    }

    private static DraftField evaluationOf(ReportSources sources, ReportNarrative narrative, NarrativePart part) {
        DraftFieldKey key = keyOf(part);
        String assessed = assessed(sources, part);
        if (present(assessed)) {
            return DraftField.evidenced(key, assessed, ReportSource.ASSESSMENT, FROM_ASSESSMENT, List.of());
        }
        if (part == NarrativePart.MOTIVATION) {
            Optional<PendingCallSuggestion> said = newestCall(sources, CallSuggestionKind.MOTIVATION);
            if (said.isPresent()) {
                return DraftField.evidenced(key, said.get().value().text(), ReportSource.CALL,
                        callLabel(said.get()), callEvidence(said.get()));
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

    private static List<DraftEntry> careerOf(CandidateResponse candidate, CvFacts cv) {
        if (!cv.employers().isEmpty()) {
            return cv.employers().stream().map(ReportDraftBuilder::careerEntryOf).toList();
        }
        List<DraftEntry> entries = new ArrayList<>();
        List<CandidateCareerEntryDto> career = candidate.career() == null ? List.of() : candidate.career();
        String employer = null;
        List<CareerLines.Role> roles = new ArrayList<>();
        for (CandidateCareerEntryDto entry : career.stream().filter(Objects::nonNull).toList()) {
            if (!present(entry.company()) && !present(entry.title())) {
                continue;
            }
            String company = present(entry.company()) ? entry.company().strip() : "";
            if (employer != null && !employer.equals(company)) {
                entries.add(new DraftEntry(employer, CareerLines.write(roles), ReportSource.RECORD, List.of()));
                roles = new ArrayList<>();
            }
            employer = company;
            roles.add(new CareerLines.Role(orEmpty(entry.title()), orEmpty(entry.period()), "", List.of()));
        }
        if (employer != null) {
            entries.add(new DraftEntry(employer, CareerLines.write(roles), ReportSource.RECORD, List.of()));
        }
        return entries;
    }

    private static DraftEntry careerEntryOf(CvEmployer employer) {
        List<CareerLines.Role> roles = employer.roles().stream()
                .map(role -> new CareerLines.Role(role.title(), orEmpty(role.dates()), orEmpty(role.remit()),
                        role.achievements()))
                .toList();
        return new DraftEntry(employer.name(), CareerLines.write(roles), ReportSource.CV,
                employer.roles().stream().map(CvEmployerRole::snippet).filter(ReportDraftBuilder::present).distinct()
                        .map(snippet -> new DraftEvidence(FROM_CV, snippet)).toList());
    }

    private static List<DraftEntry> educationOf(CandidateResponse candidate, CvFacts cv) {
        if (!cv.education().isEmpty()) {
            return studiesOf(cv.education());
        }
        List<CandidateEducationEntryDto> education = candidate.education() == null ? List.of()
                : candidate.education();
        return education.stream().filter(Objects::nonNull).filter(entry -> present(entry.school()))
                .map(entry -> new DraftEntry(entry.school().strip(), orEmpty(joined(SEPARATOR, entry.degree(),
                        entry.period())), ReportSource.RECORD, List.of()))
                .toList();
    }

    private static List<DraftEntry> trainingOf(CvFacts cv) {
        return studiesOf(cv.training());
    }

    /** A study with nothing but its name keeps the name as its line, so it is not left out as blank. */
    private static List<DraftEntry> studiesOf(List<CvStudy> studies) {
        return studies.stream()
                .map(study -> new DraftEntry(study.name(), Optional.ofNullable(joined(SEPARATOR, study.detail(),
                        study.dates())).orElse(study.name()), ReportSource.CV,
                        List.of(new DraftEvidence(FROM_CV, study.snippet()))))
                .toList();
    }

    private static Optional<PendingCallSuggestion> newestCall(ReportSources sources, CallSuggestionKind kind) {
        return sources.callSuggestions().stream()
                .filter(suggestion -> suggestion.kind() == kind && suggestion.value() != null)
                .findFirst();
    }

    private static String callLabel(PendingCallSuggestion call) {
        String day = call.callStartsAt() == null ? null : "Call" + SEPARATOR + CALL_DAY.format(call.callStartsAt());
        String label = day == null ? "Call" : day;
        return present(call.at()) ? label + ", " + call.at().strip() : label;
    }

    private static List<DraftEvidence> callEvidence(PendingCallSuggestion call) {
        return present(call.said()) ? List.of(new DraftEvidence(callLabel(call), call.said().strip())) : List.of();
    }

    private static MoveExpectationsDto expectationsOf(CandidateResponse candidate) {
        CandidateCompensationDto pay = candidate.compensation();
        return pay == null || pay.expectations() == null
                ? new MoveExpectationsDto(null, null, null, null, null, null) : pay.expectations();
    }

    private static boolean hasWrittenReport(ScorecardReportDto report) {
        return report != null && Stream.of(report.careerSummary(), report.coreValue(), report.concerns(),
                report.workingStyle(), report.motivation()).anyMatch(ReportDraftBuilder::present);
    }

    /** The present parts, stripped and joined; null where none is. */
    static String joined(String separator, String... parts) {
        String text = Stream.of(parts).filter(ReportDraftBuilder::present).map(String::strip)
                .collect(Collectors.joining(separator));
        return text.isEmpty() ? null : text;
    }

    private static boolean present(String text) {
        return text != null && !text.isBlank();
    }

    private static String orEmpty(String text) {
        return text == null ? "" : text.strip();
    }
}
