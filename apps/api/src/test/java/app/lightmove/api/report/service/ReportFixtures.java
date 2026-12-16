package app.lightmove.api.report.service;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import app.lightmove.api.candidate.dto.CandidatePipelineStageDto;
import app.lightmove.api.candidate.dto.CandidateResponse;
import app.lightmove.api.candidate.model.PersonDemographics;
import app.lightmove.api.common.constant.BaseSalaryMode;
import app.lightmove.api.core.config.LightMoveProperties;
import app.lightmove.api.core.config.ReportSettings;
import app.lightmove.api.position.dto.CompensationDto;
import app.lightmove.api.report.model.ExecutiveRow;
import app.lightmove.api.report.model.ReportSources;
import app.lightmove.api.triagecompany.dto.TriageCompanyResponse;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** The rows a reporter reads, built with only the fields a chapter looks at. */
final class ReportFixtures {

    static final CandidatePipelineStageDto IDENTIFIED =
            new CandidatePipelineStageDto("identified", "Identified", "neutral", 1);

    private ReportFixtures() {
    }

    static TriageCompanyResponse company(String name, String industry) {
        return new TriageCompanyResponse(UUID.randomUUID(), null, "manual", "inUniverse", null, false, name,
                industry, null, null, null, null, null, null, null, null, null, null, Map.of(), Instant.EPOCH, null, null, null);
    }

    /** An executive mapped at {@code company}, or at no universe company where it is null. */
    static ExecutiveRow executive(String fullName, TriageCompanyResponse company, String seniority, String country,
                                  PersonDemographics demographics, Instant addedAt) {
        CandidateResponse person = new CandidateResponse(UUID.randomUUID(), company == null ? null : company.id(),
                company == null ? "Somewhere Untriaged" : company.companyName(), fullName, null, seniority,
                "identified", null, country, null, null, Set.of(), null, null,
                List.of(), List.of(), List.of(), List.of(), "manual", null, Map.of(), addedAt, null, null, null,
                false, "Identified", "neutral", false, IDENTIFIED, addedAt, true,
                "inUniverse", null);
        return new ExecutiveRow(person, company, Integer.MAX_VALUE, demographics);
    }

    static ReportSources sources(List<TriageCompanyResponse> universe, List<ExecutiveRow> executives) {
        return new ReportSources(null, universe, universe.size(), executives, executives.size(),
                new CompensationDto("USD", null, null, BaseSalaryMode.ANNUAL, null, null, null, null, null, List.of()));
    }

    static LightMoveProperties capped(ReportSettings caps) {
        LightMoveProperties properties = mock(LightMoveProperties.class);
        when(properties.report()).thenReturn(caps);
        return properties;
    }
}
