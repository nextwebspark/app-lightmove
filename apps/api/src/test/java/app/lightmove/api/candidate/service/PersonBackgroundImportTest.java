package app.lightmove.api.candidate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import app.lightmove.api.candidate.constant.CandidateSource;
import app.lightmove.api.candidate.constant.Gender;
import app.lightmove.api.candidate.constant.LocalNational;
import app.lightmove.api.candidate.model.Candidate;
import app.lightmove.api.candidate.model.CandidateCompensation;
import app.lightmove.api.candidate.model.CandidateDetails;
import app.lightmove.api.candidate.model.CandidateProfile;
import app.lightmove.api.candidate.model.ImportedBackground;
import app.lightmove.api.candidate.model.MoveExpectations;
import app.lightmove.api.candidate.model.Person;
import app.lightmove.api.candidate.model.PipelineTestStatuses;
import app.lightmove.api.candidate.repository.CandidateRepository;
import app.lightmove.api.core.audit.service.AuditService;
import app.lightmove.api.core.stream.ProjectStreamPublisher;
import app.lightmove.api.project.repository.ProjectRepository;
import app.lightmove.api.triagecompany.constant.TriageCompanyStatus;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/** An import's background is one write for the whole sheet: the project and its executives read once, not per row. */
class PersonBackgroundImportTest {

    private static final UUID WORKSPACE = UUID.randomUUID();
    private static final UUID PROJECT = UUID.randomUUID();

    private final ProjectRepository projects = mock(ProjectRepository.class);
    private final CandidateRepository candidates = mock(CandidateRepository.class);
    private final PersonBackgroundService backgrounds = new PersonBackgroundService(projects, candidates,
            mock(PersonActivityRecorder.class), mock(ProjectStreamPublisher.class),
            mock(AuditService.class, RETURNS_DEEP_STUBS));

    @Test
    @DisplayName("every row is laid over what is held in one read, in sheet order, a blank cell keeping the stored value")
    void everyRowIsWrittenAfterOneRead() {
        Candidate layla = filed();
        Candidate omar = filed();
        when(candidates.findWithPersonByProjectIdAndIdIn(eq(PROJECT), anyCollection())).thenReturn(List.of(layla, omar));

        backgrounds.recordFromImport(UUID.randomUUID(), WORKSPACE, PROJECT, List.of(
                new ImportedBackground(layla.getId(), LocalNational.NOT_LOCAL_NATIONAL, "LB", Gender.FEMALE),
                new ImportedBackground(omar.getId(), null, null, Gender.MALE),
                new ImportedBackground(layla.getId(), LocalNational.UAE_NATIONAL, null, null)), null);

        verify(projects, times(1)).requireInWorkspace(PROJECT, WORKSPACE);
        verify(candidates, times(1)).findWithPersonByProjectIdAndIdIn(eq(PROJECT), anyCollection());
        verify(candidates, never()).requireInProject(any(), any());
        Person person = layla.getPerson();
        assertThat(person.getLocalNational()).as("the later row wins").isEqualTo(LocalNational.UAE_NATIONAL);
        assertThat(person.getNationality()).isEqualTo("LB");
        assertThat(person.getGender()).isEqualTo(Gender.FEMALE);
        assertThat(omar.getPerson().getGender()).isEqualTo(Gender.MALE);
    }

    @Test
    @DisplayName("a sheet whose rows state no background reads nothing at all")
    void aSheetStatingNothingReadsNothing() {
        backgrounds.recordFromImport(UUID.randomUUID(), WORKSPACE, PROJECT,
                List.of(new ImportedBackground(UUID.randomUUID(), null, null, null)), null);

        verifyNoInteractions(projects, candidates);
    }

    private static Candidate filed() {
        CandidateDetails details = new CandidateDetails("Someone", null, null, null, null, null, null, null, null,
                null, null, null, CandidateCompensation.unknown(), MoveExpectations.unknown(), CandidateProfile.empty(),
                null);
        Person person = Person.founded(WORKSPACE, UUID.randomUUID(), CandidateSource.MANUAL, details);
        Candidate candidate = Candidate.mapped(PROJECT, UUID.randomUUID(), null, TriageCompanyStatus.IN_UNIVERSE,
                person, CandidateSource.MANUAL, PipelineTestStatuses.identified(), details);
        ReflectionTestUtils.setField(candidate, "id", UUID.randomUUID());
        return candidate;
    }
}
