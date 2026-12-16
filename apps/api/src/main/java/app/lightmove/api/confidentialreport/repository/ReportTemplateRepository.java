package app.lightmove.api.confidentialreport.repository;

import app.lightmove.api.confidentialreport.model.ReportTemplate;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** A workspace's uploaded report templates, every finder within a workspace. */
public interface ReportTemplateRepository extends JpaRepository<ReportTemplate, UUID> {

    List<ReportTemplate> findByWorkspaceIdOrderByCreatedAt(UUID workspaceId);

    Optional<ReportTemplate> findByIdAndWorkspaceId(UUID id, UUID workspaceId);

    long countByWorkspaceId(UUID workspaceId);

    /** Held until the transaction ends, so two changes to one template are made one after the other. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT template FROM ReportTemplate template WHERE template.id = :id"
            + " AND template.workspaceId = :workspaceId")
    Optional<ReportTemplate> findLockedByIdAndWorkspaceId(@Param("id") UUID id,
                                                          @Param("workspaceId") UUID workspaceId);
}
