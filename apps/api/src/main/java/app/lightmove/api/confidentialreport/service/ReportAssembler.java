package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.candidate.dto.CandidateCompensationDto;
import app.lightmove.api.candidate.dto.CandidateScorecardResponse;
import app.lightmove.api.candidate.dto.MoveExpectationsDto;
import app.lightmove.api.candidate.dto.ScorecardCriterionResponse;
import app.lightmove.api.candidate.dto.ScorecardPanelResponse;
import app.lightmove.api.confidentialreport.constant.DraftFieldKey;
import app.lightmove.api.confidentialreport.model.ConfidentialReport;
import app.lightmove.api.confidentialreport.model.DraftEntry;
import app.lightmove.api.confidentialreport.model.DraftWrittenPart;
import app.lightmove.api.confidentialreport.model.ReportCompetencies;
import app.lightmove.api.confidentialreport.model.ReportCompetency;
import app.lightmove.api.confidentialreport.model.ReportCompetencyGroup;
import app.lightmove.api.confidentialreport.model.ReportConsultant;
import app.lightmove.api.confidentialreport.model.ReportDraft;
import app.lightmove.api.confidentialreport.model.ReportEmployer;
import app.lightmove.api.confidentialreport.model.ReportEvaluation;
import app.lightmove.api.confidentialreport.model.ReportFact;
import app.lightmove.api.confidentialreport.model.ReportPackage;
import app.lightmove.api.confidentialreport.model.ReportPosition;
import app.lightmove.api.confidentialreport.model.ReportRole;
import app.lightmove.api.confidentialreport.model.ReportStudy;
import app.lightmove.api.core.storage.model.EncodedImage;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import org.jspecify.annotations.Nullable;

/**
 * A settled draft, with the package and the competency scores as the record and the Assessment tab hold them now, made
 * into the report a template draws. The words of its labels are English, as the Standard template's are.
 */
final class ReportAssembler {

    static final String COMPETENCY_INTRO = "Scored out of 10 against the competencies in the position's brief,"
            + " weighted as agreed for this appointment.";
    private static final String STUDY_SEPARATOR = " · ";
    private static final Pattern LINE = Pattern.compile("\\R");
    private static final Pattern BULLET = Pattern.compile("^[-•*]\\s*");
    private static final Pattern DATES = Pattern.compile(".*\\b((19|20)\\d{2}|present|now|current)\\b.*",
            Pattern.CASE_INSENSITIVE);

    private ReportAssembler() {
    }

    static ConfidentialReport assemble(LocalDate date, ReportDraft draft, ReportPosition livePosition,
                                       ReportConsultant creator, CandidateCompensationDto pay,
                                       CandidateScorecardResponse scorecard, @Nullable EncodedImage photo) {
        ReportPosition position = new ReportPosition(
                draft.valueOf(DraftFieldKey.POSITION_TITLE).orElse(livePosition.title()),
                livePosition.clientLabel(),
                draft.valueOf(DraftFieldKey.CLIENT).orElse(null));
        return new ConfidentialReport(date, position, creator,
                draft.valueOf(DraftFieldKey.CANDIDATE_NAME).orElseThrow(),
                detailsOf(draft), packageOf(pay), careerOf(draft.career()), studiesOf(draft.education()),
                studiesOf(draft.training()), evaluationOf(draft), competenciesOf(scorecard),
                writtenOf(draft.written(), null), photo);
    }

    private static List<ReportFact> detailsOf(ReportDraft draft) {
        return List.of(
                fact(draft, DraftFieldKey.CURRENT_ROLE, "Current role"),
                fact(draft, DraftFieldKey.LOCATION, "Location"),
                fact(draft, DraftFieldKey.NATIONALITY, "Nationality"),
                fact(draft, DraftFieldKey.LANGUAGES, "Languages"),
                fact(draft, DraftFieldKey.CONTACT, "Contact"),
                fact(draft, DraftFieldKey.NOTICE_PERIOD, "Notice period"),
                fact(draft, DraftFieldKey.AVAILABLE_FROM, "Available from"),
                fact(draft, DraftFieldKey.MOBILITY, "Mobility"));
    }

    private static ReportFact fact(ReportDraft draft, DraftFieldKey key, String label) {
        return new ReportFact(label, draft.valueOf(key).orElse(null));
    }

    private static ReportPackage packageOf(CandidateCompensationDto pay) {
        if (pay == null) {
            return null;
        }
        MoveExpectationsDto expected = pay.expectations();
        return new ReportPackage(pay.currency(), pay.baseSalary(), pay.bonus(), pay.allowances(),
                pay.longTermIncentive(),
                expected == null ? null : expected.expectedBaseSalary(),
                expected == null ? null : expected.expectedTotalPackage(),
                expected == null ? null : expected.expectedPackageNote());
    }

    private static List<ReportEmployer> careerOf(List<DraftEntry> career) {
        return career.stream().filter(entry -> !entry.isEmpty()).map(entry -> {
            List<ReportRole> read = CareerLines.read(entry.text());
            List<ReportRole> roles = IntStream.range(0, read.size())
                    .mapToObj(index -> read.get(index).withWritten(writtenOf(entry.written(), index)))
                    .toList();
            return new ReportEmployer(entry.title(), CareerLines.spanOf(roles), roles,
                    writtenOf(entry.written(), null));
        }).filter(employer -> !employer.roles().isEmpty()).toList();
    }

    /** The written parts said, by tag: those of one role, or ({@code role} null) the entry's or the report's own. */
    private static Map<String, String> writtenOf(List<DraftWrittenPart> parts, @Nullable Integer role) {
        Map<String, String> written = new LinkedHashMap<>();
        parts.stream().filter(part -> !part.isEmpty() && Objects.equals(part.role(), role))
                .forEach(part -> written.put(part.tag(), part.value()));
        return written;
    }

    /** "Executive MBA · 2015 – 2017": the last part is its dates when it reads as dates, the rest its detail. */
    static List<ReportStudy> studiesOf(List<DraftEntry> studies) {
        return studies.stream().filter(entry -> !entry.isEmpty()).map(entry -> {
            String line = LINE.matcher(entry.text().strip()).replaceAll(" ");
            int last = line.lastIndexOf(STUDY_SEPARATOR);
            String when = "";
            String detail = line;
            if (last >= 0 && DATES.matcher(line.substring(last + STUDY_SEPARATOR.length())).matches()) {
                when = line.substring(last + STUDY_SEPARATOR.length()).strip();
                detail = line.substring(0, last).strip();
            } else if (last < 0 && DATES.matcher(line).matches() && line.length() <= 24) {
                when = line;
                detail = "";
            }
            return new ReportStudy(when, entry.title(), detail.equalsIgnoreCase(entry.title()) ? "" : detail,
                    writtenOf(entry.written(), null));
        }).toList();
    }

    private static ReportEvaluation evaluationOf(ReportDraft draft) {
        return new ReportEvaluation(
                paragraphsOf(draft, DraftFieldKey.SUMMARY),
                paragraphsOf(draft, DraftFieldKey.BRINGS),
                paragraphsOf(draft, DraftFieldKey.WORKING_STYLE),
                paragraphsOf(draft, DraftFieldKey.MOTIVATION));
    }

    /** One paragraph (or, for what they bring, one point) per line; a bullet the researcher typed is dropped. */
    private static List<String> paragraphsOf(ReportDraft draft, DraftFieldKey key) {
        return draft.valueOf(key).stream()
                .flatMap(text -> Arrays.stream(LINE.split(text)))
                .map(line -> BULLET.matcher(line.strip()).replaceFirst("").strip())
                .filter(line -> !line.isEmpty())
                .toList();
    }

    /** Left out until the assessment has scored something: a table of dashes says nothing to a client. */
    private static ReportCompetencies competenciesOf(CandidateScorecardResponse scorecard) {
        if (scorecard == null || scorecard.scoredCount() == 0) {
            return null;
        }
        List<ReportCompetencyGroup> groups = scorecard.panels().stream()
                .filter(panel -> !panel.criteria().isEmpty())
                .map(ReportAssembler::groupOf)
                .toList();
        return new ReportCompetencies(COMPETENCY_INTRO, BigDecimal.valueOf(scorecard.overall()), groups);
    }

    private static ReportCompetencyGroup groupOf(ScorecardPanelResponse panel) {
        return new ReportCompetencyGroup(labelOf(panel.panel()), panel.share(), BigDecimal.valueOf(panel.points()),
                panel.criteria().stream().map(ReportAssembler::competencyOf).toList());
    }

    private static ReportCompetency competencyOf(ScorecardCriterionResponse criterion) {
        return new ReportCompetency(criterion.name(), (int) Math.round(criterion.weightInPanel()),
                criterion.score() == null ? null : BigDecimal.valueOf(criterion.score()));
    }

    private static String labelOf(String panel) {
        return panel == null || panel.isEmpty() ? ""
                : panel.substring(0, 1).toUpperCase(Locale.ROOT) + panel.substring(1);
    }
}
