package app.lightmove.api.migration.repository;

import app.lightmove.api.core.migration.constant.SourceSystem;
import app.lightmove.api.migration.model.FormerColleague;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FormerColleagueRepository extends JpaRepository<FormerColleague, UUID> {

    Optional<FormerColleague> findByWorkspaceIdAndSourceSystemAndSourceUserId(
            UUID workspaceId, SourceSystem sourceSystem, String sourceUserId);

    List<FormerColleague> findByWorkspaceId(UUID workspaceId);

    boolean existsByWorkspaceIdAndUserId(UUID workspaceId, UUID userId);
}
