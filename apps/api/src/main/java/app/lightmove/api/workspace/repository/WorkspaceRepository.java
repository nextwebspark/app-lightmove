package app.lightmove.api.workspace.repository;

import app.lightmove.api.workspace.constant.WorkspaceStatus;
import app.lightmove.api.workspace.model.Workspace;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface WorkspaceRepository extends JpaRepository<Workspace, UUID> {

    boolean existsBySlug(String slug);

    /** Roster changes wait their turn, so two admins stepping each other down cannot both count the other. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select w from Workspace w where w.id = :id")
    Optional<Workspace> lockForRosterChange(UUID id);

    /** Held against the purge's claim, which takes the same row {@code FOR UPDATE}: a restore and a purge never race. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT w FROM Workspace w WHERE w.id = :id")
    Optional<Workspace> lockById(UUID id);

    /** The console's firm picker: every live workspace, never a sandbox, by name. */
    @Query("""
            SELECT w FROM Workspace w
             WHERE w.status = app.lightmove.api.workspace.constant.WorkspaceStatus.ACTIVE
               AND w.deletedAt IS NULL AND w.sandboxFor IS NULL
             ORDER BY lower(w.name)""")
    List<Workspace> findEligibleFirms();

    /**
     * The firm, still live, held FOR SHARE until the caller's transaction ends: its deletion and the purge's claim both
     * write the row, so neither can land between this answer and the caller's write.
     */
    @Query(value = """
            SELECT id FROM app_lm_workspace
             WHERE id = :id AND status = 'ACTIVE' AND deleted_at IS NULL AND sandbox_for IS NULL
               FOR SHARE""", nativeQuery = true)
    Optional<UUID> lockLiveFirm(UUID id);

    List<Workspace> findBySandboxForAndStatus(UUID sandboxFor, WorkspaceStatus status);
}
