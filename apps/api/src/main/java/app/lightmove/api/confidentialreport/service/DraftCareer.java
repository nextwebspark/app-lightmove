package app.lightmove.api.confidentialreport.service;

import static app.lightmove.api.confidentialreport.service.NullSafe.joined;
import static app.lightmove.api.confidentialreport.service.NullSafe.orEmpty;
import static app.lightmove.api.confidentialreport.service.NullSafe.withoutNulls;

import app.lightmove.api.candidate.dto.CandidateCareerEntryDto;
import app.lightmove.api.candidate.dto.CandidateResponse;
import app.lightmove.api.confidentialreport.constant.ReportSource;
import app.lightmove.api.confidentialreport.dto.ReportDraftLimits;
import app.lightmove.api.confidentialreport.model.CvEmployer;
import app.lightmove.api.confidentialreport.model.CvEmployerRole;
import app.lightmove.api.confidentialreport.model.CvFacts;
import app.lightmove.api.confidentialreport.model.CvStudy;
import app.lightmove.api.confidentialreport.model.DraftEntry;
import app.lightmove.api.confidentialreport.model.DraftEvidence;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.util.StringUtils;

/**
 * A draft's career, education and training: the CV's where it read any, otherwise the record's. Each list and entry is
 * held to what the review panel may send back, since it sends a whole list when one entry changes: an employer's lines
 * past the limit are left off whole, so what is kept still reads back as the same roles.
 */
final class DraftCareer {

    private static final String SEPARATOR = " · ";

    private DraftCareer() {
    }

    static List<DraftEntry> careerOf(CandidateResponse candidate, CvFacts cv) {
        if (!cv.employers().isEmpty()) {
            return fitted(cv.employers().stream().map(DraftCareer::careerEntryOf).toList());
        }
        List<DraftEntry> entries = new ArrayList<>();
        String employer = null;
        List<CareerLines.Role> roles = new ArrayList<>();
        for (CandidateCareerEntryDto entry : withoutNulls(candidate.career())) {
            if (!StringUtils.hasText(entry.company()) && !StringUtils.hasText(entry.title())) {
                continue;
            }
            String company = orEmpty(entry.company());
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
        return fitted(entries);
    }

    static List<DraftEntry> educationOf(CandidateResponse candidate, CvFacts cv) {
        if (!cv.education().isEmpty()) {
            return studiesOf(cv.education());
        }
        return fitted(withoutNulls(candidate.education()).stream()
                .filter(entry -> StringUtils.hasText(entry.school()))
                .map(entry -> new DraftEntry(entry.school().strip(),
                        orEmpty(joined(SEPARATOR, entry.degree(), entry.period())), ReportSource.RECORD, List.of()))
                .toList());
    }

    static List<DraftEntry> trainingOf(CvFacts cv) {
        return studiesOf(cv.training());
    }

    private static DraftEntry careerEntryOf(CvEmployer employer) {
        List<CareerLines.Role> roles = employer.roles().stream()
                .map(role -> new CareerLines.Role(role.title(), orEmpty(role.dates()), orEmpty(role.remit()),
                        role.achievements()))
                .toList();
        return new DraftEntry(employer.name(), CareerLines.write(roles), ReportSource.CV,
                employer.roles().stream().map(CvEmployerRole::snippet).filter(StringUtils::hasText).distinct()
                        .map(DraftEvidence::fromCv).toList());
    }

    /** A study with nothing but its name keeps the name as its line, so it is not left out as blank. */
    private static List<DraftEntry> studiesOf(List<CvStudy> studies) {
        return fitted(studies.stream()
                .map(study -> new DraftEntry(study.name(), Optional.ofNullable(joined(SEPARATOR, study.detail(),
                        study.dates())).orElse(study.name()), ReportSource.CV,
                        List.of(DraftEvidence.fromCv(study.snippet()))))
                .toList());
    }

    private static List<DraftEntry> fitted(List<DraftEntry> entries) {
        return entries.stream().limit(ReportDraftLimits.MOST_ENTRIES)
                .map(entry -> new DraftEntry(cut(entry.title(), ReportDraftLimits.LONGEST_TITLE),
                        wholeLinesWithin(entry.text(), ReportDraftLimits.LONGEST_VALUE), entry.source(),
                        entry.evidence()))
                .toList();
    }

    private static String wholeLinesWithin(String text, int max) {
        if (text.length() <= max) {
            return text;
        }
        StringBuilder kept = new StringBuilder();
        for (String line : text.split("\n")) {
            int needed = kept.isEmpty() ? line.length() : kept.length() + 1 + line.length();
            if (needed > max) {
                break;
            }
            if (!kept.isEmpty()) {
                kept.append('\n');
            }
            kept.append(line);
        }
        return kept.isEmpty() ? cut(text, max) : kept.toString();
    }

    private static String cut(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max).strip();
    }
}
