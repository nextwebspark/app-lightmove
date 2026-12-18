package app.lightmove.api.enrichment.importrun.model;

import app.lightmove.api.candidate.constant.CandidateFiling;
import app.lightmove.api.enrichment.importrun.constant.ImportEnrichmentKind;
import java.util.UUID;
import org.springframework.modulith.NamedInterface;

/**
 * One person or company an import filed with a LinkedIn link: a candidate's or a triage company's id, its slug, and for a
 * person what the row's filing created; null for a company.
 */
@NamedInterface(name = "api", propagate = false)
public record ImportEnrichmentTarget(ImportEnrichmentKind kind, UUID targetId, String linkedinSlug,
                                     CandidateFiling filing) {

    public static ImportEnrichmentTarget company(UUID triageCompanyId, String linkedinSlug) {
        return new ImportEnrichmentTarget(ImportEnrichmentKind.COMPANY, triageCompanyId, linkedinSlug, null);
    }
}
