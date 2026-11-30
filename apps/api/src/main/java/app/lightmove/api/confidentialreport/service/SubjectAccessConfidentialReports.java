package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.candidate.model.SubjectAccessContribution;
import app.lightmove.api.candidate.model.SubjectAccessSection;
import app.lightmove.api.candidate.model.SubjectAccessSubject;
import app.lightmove.api.candidate.service.SubjectAccessContributor;
import app.lightmove.api.common.constant.AiUse;
import app.lightmove.api.core.export.service.RowSnapshotReader;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * A subject access export's confidential reports (#919): each position's latest draft, every value with where it came
 * from, and the model's uses any draft made. The created report is one of the person's documents and leaves with them.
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
            if (Boolean.TRUE.equals(report.get("ai_read_cv"))) {
                uses.add(AiUse.REPORT_CV_FACTS);
            }
            if (Boolean.TRUE.equals(report.get("ai_wrote_evaluation"))) {
                uses.add(AiUse.REPORT_NARRATIVE);
            }
            if (Boolean.TRUE.equals(report.get("ai_wrote_template_parts"))) {
                uses.add(AiUse.REPORT_TEMPLATE_PARTS);
            }
        }
        return new SubjectAccessContribution(
                List.of(new SubjectAccessSection("confidentialReports", "Confidential reports", reports)), uses);
    }
}
