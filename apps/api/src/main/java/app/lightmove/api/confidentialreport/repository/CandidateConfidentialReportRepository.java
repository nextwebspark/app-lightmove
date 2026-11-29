package app.lightmove.api.confidentialreport.repository;

import app.lightmove.api.confidentialreport.model.CandidateConfidentialReport;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** One report per person per position, every finder within a workspace. */
public interface CandidateConfidentialReportRepository extends JpaRepository<CandidateConfidentialReport, UUID> {

    /** Held until the transaction ends, so a claim taken meanwhile skips the row rather than racing the write. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT report FROM CandidateConfidentialReport report WHERE report.id = :id"
            + " AND report.workspaceId = :workspaceId")
    Optional<CandidateConfidentialReport> findLockedByIdAndWorkspaceId(@Param("id") UUID id,
                                                                       @Param("workspaceId") UUID workspaceId);

    Optional<CandidateConfidentialReport> findByWorkspaceIdAndProjectIdAndPersonId(UUID workspaceId, UUID projectId,
                                                                                   UUID personId);

    /** Held until the transaction ends, so a second start, keep or discard waits and then sees what this one did. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT report FROM CandidateConfidentialReport report WHERE report.workspaceId = :workspaceId"
            + " AND report.projectId = :projectId AND report.personId = :personId")
    Optional<CandidateConfidentialReport> findLockedByWorkspaceIdAndProjectIdAndPersonId(
            @Param("workspaceId") UUID workspaceId, @Param("projectId") UUID projectId,
            @Param("personId") UUID personId);
}
