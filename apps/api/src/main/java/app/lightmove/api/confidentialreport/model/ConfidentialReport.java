package app.lightmove.api.confidentialreport.model;

import app.lightmove.api.core.storage.model.EncodedImage;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * What one confidential report says about a candidate for a position, worded but not yet laid out: any template draws
 * it. A part with nothing in it — no package, an empty career, no photo — is left out of the document rather than drawn
 * empty.
 */
public record ConfidentialReport(LocalDate date, ReportPosition position, ReportConsultant consultant,
                                 String candidateName, List<ReportFact> details, ReportPackage pay,
                                 List<ReportEmployer> career, List<ReportStudy> education, List<ReportStudy> training,
                                 ReportEvaluation evaluation, ReportCompetencies competencies,
                                 Map<String, String> written, @Nullable EncodedImage photo) {

    public ConfidentialReport {
        details = List.copyOf(details);
        career = List.copyOf(career);
        education = List.copyOf(education);
        training = List.copyOf(training);
        written = written == null ? Map.of() : Map.copyOf(written);
    }

    public ConfidentialReport(LocalDate date, ReportPosition position, ReportConsultant consultant,
                              String candidateName, List<ReportFact> details, ReportPackage pay,
                              List<ReportEmployer> career, List<ReportStudy> education, List<ReportStudy> training,
                              ReportEvaluation evaluation, ReportCompetencies competencies) {
        this(date, position, consultant, candidateName, details, pay, career, education, training, evaluation,
                competencies, Map.of(), null);
    }
}
