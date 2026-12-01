package app.lightmove.api.migration.model;

import app.lightmove.api.core.migration.constant.SourceSystem;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Which workspace a former colleague's placeholder user belongs to, and the source user it stands for (V262, F3). */
@Entity
@Table(name = "app_lm_former_colleague")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FormerColleague {

    @Id
    @GeneratedValue
    private UUID id;

    @Column(name = "workspace_id", nullable = false, updatable = false)
    private UUID workspaceId;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_system", nullable = false, updatable = false, length = 32)
    private SourceSystem sourceSystem;

    @Column(name = "source_user_id", nullable = false, updatable = false, length = SourceRecordKey.MAX_ID)
    private String sourceUserId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public static FormerColleague of(UUID workspaceId, UUID userId, SourceSystem sourceSystem, String sourceUserId,
                                     Instant now) {
        FormerColleague colleague = new FormerColleague();
        colleague.workspaceId = workspaceId;
        colleague.userId = userId;
        colleague.sourceSystem = sourceSystem;
        colleague.sourceUserId = sourceUserId;
        colleague.createdAt = now;
        return colleague;
    }
}
