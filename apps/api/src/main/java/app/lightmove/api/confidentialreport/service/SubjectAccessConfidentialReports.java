package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.candidate.model.SubjectAccessContribution;
import app.lightmove.api.candidate.model.SubjectAccessSection;
import app.lightmove.api.candidate.model.SubjectAccessSubject;
import app.lightmove.api.candidate.service.SubjectAccessContributor;
import app.lightmove.api.common.constant.AiUse;
import app.lightmove.api.confidentialreport.constant.ReportSource;
import app.lightmove.api.core.export.service.RowSnapshotReader;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/**
 * A subject access export's confidential reports (#919): each position's latest draft, every value with where it came
 * from. The created report itself is one of the person's documents and leaves with them; the worker's claim is withheld.
 */
@Component
@RequiredArgsConstructor
class SubjectAccessConfidentialReports implements SubjectAccessContributor {

    private final RowSnapshotReader rows;

    @Override
    public Set<String> tables() {
        return Set.of("app_lm_confidential_report");
    }

    @Override
    public SubjectAccessContribution contributionOf(SubjectAccessSubject subject) {
        List<Map<String, Object>> reports = rows.rowsOf("""
                SELECT * FROM app_lm_confidential_report WHERE workspace_id = :workspaceId AND person_id = :personId
                ORDER BY created_at, id""", subject.parameters(),
                Set.of("workspace_id", "version", "claim_token", "claims", "heartbeat_at"));
        Set<AiUse> uses = EnumSet.noneOf(AiUse.class);
        for (Map<String, Object> report : reports) {
            if (report.get("draft") instanceof JsonNode draft) {
                if (anySourced(draft, ReportSource.CV)) {
                    uses.add(AiUse.REPORT_CV_FACTS);
                }
                if (anySourced(draft, ReportSource.AI)) {
                    uses.add(AiUse.REPORT_NARRATIVE);
                }
            }
        }
        return new SubjectAccessContribution(
                List.of(new SubjectAccessSection("confidentialReports", "Confidential reports", reports)), uses);
    }

    /** A value or entry the draft holds from {@code source}; the draft stores a source by its constant's name. */
    private static boolean anySourced(JsonNode draft, ReportSource source) {
        return Stream.of("fields", "career", "education", "training")
                .flatMap(part -> draft.path(part).valueStream())
                .anyMatch(value -> source.name().equals(value.path("source").asString(null)));
    }
}
