package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.candidate.dto.CandidateCareerEntryDto;
import app.lightmove.api.candidate.dto.CandidateCompensationDto;
import app.lightmove.api.candidate.dto.CandidateContactsDto;
import app.lightmove.api.candidate.dto.CandidateEducationEntryDto;
import app.lightmove.api.candidate.dto.CandidateEmailDto;
import app.lightmove.api.candidate.dto.CandidatePhoneDto;
import app.lightmove.api.candidate.dto.CandidateResponse;
import app.lightmove.api.candidate.dto.CandidateScorecardResponse;
import app.lightmove.api.candidate.dto.MoveExpectationsDto;
import app.lightmove.api.candidate.dto.ScorecardReportDto;
import app.lightmove.api.confidentialreport.model.CvText;
import app.lightmove.api.confidentialreport.model.ReportPosition;
import app.lightmove.api.confidentialreport.model.ReportSources;
import app.lightmove.api.notetaker.constant.CallSuggestionKind;
import app.lightmove.api.notetaker.model.PendingCallSuggestion;
import app.lightmove.api.notetaker.model.SuggestedValue;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** A fictional finance chief's sources for a report, each part changeable; nobody here exists. */
final class ReportSourcesFixture {

    static final Instant CALL_ON = Instant.parse("2026-09-14T10:00:00Z");

    String title = "Group Finance Director";
    String company = "Harbourline Holdings";
    String city = "Dubai";
    String country = "United Arab Emirates";
    String citizenship = "GB";
    Set<String> aiInferred = Set.of();
    String noticePeriod = "3 months";
    MoveExpectationsDto expectations = new MoveExpectationsDto(1_700_000L, 4_000_000L, null, "region", "GCC",
            "Jan 2027");
    List<String> languages = List.of("English", "French");
    List<CandidateCareerEntryDto> career = List.of(
            new CandidateCareerEntryDto("Harbourline Holdings", "Group Finance Director", "2019 – Present", null),
            new CandidateCareerEntryDto("Harbourline Holdings", "Head of Financial Planning", "2015 – 2019", null),
            new CandidateCareerEntryDto("Carrow & Finch", "Audit Manager", "2008 – 2015", null));
    List<CandidateEducationEntryDto> education = List.of(
            new CandidateEducationEntryDto("University of Leeds", "BSc Accounting", "2004 – 2007"));
    List<CandidateEmailDto> emails = List.of(
            new CandidateEmailDto("m.ellery@harbourline.example", "work", true, "Verified", "manual", null, true),
            new CandidateEmailDto("margot.ellery@mail.example", "personal", false, null, "manual", null, false));
    List<CandidatePhoneDto> phones = List.of(new CandidatePhoneDto("0501234567", "personal", false, null, "manual",
            null, true, "+971 50 123 4567", "+971501234567", "971", null, null));
    CvText cv = new CvText(UUID.randomUUID(), "Margot_Ellery_CV.txt", FictionalReportCandidate.CV);
    ScorecardReportDto assessed = new ScorecardReportDto(null, null, null, null, null);
    String assessmentStatus = "reviewed";
    int scored = 0;
    List<PendingCallSuggestion> calls = new ArrayList<>();
    boolean aiAllowed = true;

    ReportSourcesFixture saidInCall(CallSuggestionKind kind, SuggestedValue value, String said) {
        calls.add(new PendingCallSuggestion(kind, value, said, "12:40", CALL_ON));
        return this;
    }

    ReportSources sources() {
        CandidateResponse candidate = new CandidateResponse(UUID.randomUUID(), null, company, "Margot Ellery", title,
                null, null, null, country, city, null, aiInferred, null,
                new CandidateCompensationDto("AED", 1_450_000L, 580_000L, 560_000L, null, noticePeriod, List.of(),
                        List.of(), expectations),
                career, languages, education, List.of(), null, null, Map.of(), Instant.EPOCH, null,
                new CandidateContactsDto(emails, phones, null, null, null), UUID.randomUUID(), false, null, null,
                false, null, null, false, null, null);
        CandidateScorecardResponse assessment = new CandidateScorecardResponse(assessmentStatus, 1L, 0, scored, 4,
                List.of(), List.of(), assessed, List.of(), Map.of(), null, null, null, null, null, "open");
        return new ReportSources(candidate, citizenship, new ReportPosition("Chief Financial Officer", "Business unit",
                "Group Finance"), cv, assessment, calls, "", "", aiAllowed);
    }
}
