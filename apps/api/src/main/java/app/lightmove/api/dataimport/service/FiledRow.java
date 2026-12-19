package app.lightmove.api.dataimport.service;

import app.lightmove.api.candidate.constant.CandidateFiling;
import app.lightmove.api.candidate.dto.CandidateResponse;
import app.lightmove.api.candidate.model.ImportedBackground;
import app.lightmove.api.enrichment.importrun.constant.ImportEnrichmentKind;
import app.lightmove.api.enrichment.importrun.model.ImportEnrichmentTarget;
import app.lightmove.api.triagecompany.dto.TriageCompanyResponse;
import java.util.ArrayList;
import java.util.List;

/**
 * What one row filed and, for its person, what that filing created; the LinkedIn links its own cells named — the
 * file's links, never a stored one — and the background its cells state, written for every row at once after the sheet;
 * null without a person.
 */
record FiledRow(TriageCompanyResponse company, String companySlug, CandidateResponse person,
                CandidateFiling personFiling, String profileSlug, ImportedBackground background) {

    /** A market company is never researched: its snapshot is the market's, as the Source badge promises. */
    List<ImportEnrichmentTarget> enrichmentTargets() {
        List<ImportEnrichmentTarget> targets = new ArrayList<>(2);
        if (person != null && profileSlug != null) {
            targets.add(new ImportEnrichmentTarget(ImportEnrichmentKind.PERSON, person.id(), profileSlug,
                    personFiling));
        }
        if (company != null && companySlug != null && company.apolloAccountId() == null) {
            targets.add(ImportEnrichmentTarget.company(company.id(), companySlug));
        }
        return targets;
    }
}
