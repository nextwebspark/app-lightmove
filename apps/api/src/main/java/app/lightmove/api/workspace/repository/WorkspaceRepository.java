package app.lightmove.api.workspace.repository;

import app.lightmove.api.workspace.model.Workspace;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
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

    /** The console's firm picker: live workspaces whose name holds the text, never a sandbox. */
    @Query("""
            SELECT w FROM Workspace w
             WHERE w.status = app.lightmove.api.workspace.constant.WorkspaceStatus.ACTIVE
               AND w.deletedAt IS NULL AND w.sandboxFor IS NULL
               AND lower(w.name) LIKE lower(concat('%', :text, '%')) ESCAPE '\\'
             ORDER BY lower(w.name)""")
    List<Workspace> findEligibleFirmsNamed(String text, Pageable page);
}
