package app.lightmove.api.confidentialreport.repository;

import app.lightmove.api.confidentialreport.model.ReportSettings;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** A workspace's report branding: at most one row, none until an admin first saves it. */
public interface ReportSettingsRepository extends JpaRepository<ReportSettings, UUID> {

    Optional<ReportSettings> findByWorkspaceId(UUID workspaceId);
}
