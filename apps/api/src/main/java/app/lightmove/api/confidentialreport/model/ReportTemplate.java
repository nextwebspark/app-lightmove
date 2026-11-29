package app.lightmove.api.confidentialreport.model;

import app.lightmove.api.candidate.constant.PersonDocumentCategory;
import app.lightmove.api.confidentialreport.constant.ReportTemplateStatus;
import app.lightmove.api.core.persistence.model.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.jspecify.annotations.Nullable;

/** A workspace's own report template (V266): its name, whether it is published, and its current file. */
@Entity
@Table(name = "app_lm_report_template")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ReportTemplate extends BaseEntity {

    @Column(name = "workspace_id", nullable = false, updatable = false)
    private UUID workspaceId;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private ReportTemplateStatus status;

    @Column(name = "language", nullable = false, length = 8)
    private String language;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "default_attachments", nullable = false, columnDefinition = "jsonb")
    private List<PersonDocumentCategory> defaultAttachments;

    @Column(name = "current_version_id")
    private @Nullable UUID currentVersionId;

    @Column(name = "created_by", updatable = false)
    private @Nullable UUID createdBy;

    public static ReportTemplate uploaded(UUID workspaceId, String name, UUID createdBy) {
        ReportTemplate template = new ReportTemplate();
        template.workspaceId = workspaceId;
        template.name = name;
        template.status = ReportTemplateStatus.DRAFT;
        template.language = "en";
        template.defaultAttachments = List.of(PersonDocumentCategory.CV);
        template.createdBy = createdBy;
        return template;
    }

    /** A new file is a new draft: it is read again, and confirmed again before it is used. */
    public void currentVersion(UUID versionId) {
        this.currentVersionId = versionId;
        this.status = ReportTemplateStatus.DRAFT;
    }

    public void rename(String newName) {
        this.name = newName;
    }

    public void speaks(String newLanguage) {
        this.language = newLanguage;
    }

    public void attachByDefault(Set<PersonDocumentCategory> categories) {
        Set<PersonDocumentCategory> ordered = EnumSet.noneOf(PersonDocumentCategory.class);
        ordered.addAll(categories);
        this.defaultAttachments = List.copyOf(ordered);
    }

    public Set<PersonDocumentCategory> attachedByDefault() {
        Set<PersonDocumentCategory> ordered = EnumSet.noneOf(PersonDocumentCategory.class);
        ordered.addAll(defaultAttachments);
        return ordered;
    }

    public void publish() {
        this.status = ReportTemplateStatus.READY;
    }

    public boolean isReady() {
        return status == ReportTemplateStatus.READY;
    }
}
