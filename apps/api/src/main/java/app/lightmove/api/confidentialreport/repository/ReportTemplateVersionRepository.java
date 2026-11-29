package app.lightmove.api.confidentialreport.repository;

import app.lightmove.api.confidentialreport.model.ReportTemplateVersion;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** The files of a workspace's report templates, every finder within a workspace. */
public interface ReportTemplateVersionRepository extends JpaRepository<ReportTemplateVersion, UUID> {

    Optional<ReportTemplateVersion> findByIdAndWorkspaceId(UUID id, UUID workspaceId);

    List<ReportTemplateVersion> findByTemplateIdAndWorkspaceId(UUID templateId, UUID workspaceId);

    List<ReportTemplateVersion> findByIdInAndWorkspaceId(Collection<UUID> ids, UUID workspaceId);

    @Query("SELECT coalesce(max(version.versionNo), 0) FROM ReportTemplateVersion version"
            + " WHERE version.templateId = :templateId AND version.workspaceId = :workspaceId")
    int latestVersionNoOf(@Param("templateId") UUID templateId, @Param("workspaceId") UUID workspaceId);

    /** Held until the transaction ends: the worker's write and the admin's edits are made one after the other. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT version FROM ReportTemplateVersion version WHERE version.id = :id"
            + " AND version.workspaceId = :workspaceId")
    Optional<ReportTemplateVersion> findLockedByIdAndWorkspaceId(@Param("id") UUID id,
                                                                 @Param("workspaceId") UUID workspaceId);
}
