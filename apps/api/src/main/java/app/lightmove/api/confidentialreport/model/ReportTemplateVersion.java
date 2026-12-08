package app.lightmove.api.confidentialreport.model;

import app.lightmove.api.confidentialreport.constant.TemplateReadFailure;
import app.lightmove.api.confidentialreport.constant.TemplateReadStatus;
import app.lightmove.api.core.persistence.model.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.jspecify.annotations.Nullable;

/**
 * One file of a report template (V276): as uploaded and cleaned, what reading it found ({@link TemplateMapping}) and
 * the tagged copy reports are made from. The worker claims it in SQL to read it.
 */
@Entity
@Table(name = "app_lm_report_template_version")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ReportTemplateVersion extends BaseEntity {

    @Column(name = "workspace_id", nullable = false, updatable = false)
    private UUID workspaceId;

    @Column(name = "template_id", nullable = false, updatable = false)
    private UUID templateId;

    @Column(name = "version_no", nullable = false, updatable = false)
    private int versionNo;

    @Column(name = "file_name", nullable = false, updatable = false)
    private String fileName;

    @Column(name = "size_bytes", nullable = false, updatable = false)
    private long sizeBytes;

    @Column(name = "sha256", nullable = false, updatable = false, length = 64)
    private String sha256;

    @Column(name = "original_storage_key", nullable = false, updatable = false)
    private String originalStorageKey;

    @Column(name = "tagged_storage_key")
    private @Nullable String taggedStorageKey;

    @Column(name = "tagged_by_hand", nullable = false)
    private boolean taggedByHand;

    @Enumerated(EnumType.STRING)
    @Column(name = "read_status", nullable = false, length = 16)
    private TemplateReadStatus readStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "read_failure", length = 32)
    private @Nullable TemplateReadFailure readFailure;

    @Column(name = "hint", length = 500)
    private @Nullable String hint;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "outline", columnDefinition = "jsonb")
    private @Nullable TemplateOutline outline;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "mapping", columnDefinition = "jsonb")
    private @Nullable TemplateMapping mapping;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "font_warnings", nullable = false, columnDefinition = "jsonb")
    private List<String> fontWarnings;

    @Column(name = "requested_by")
    private @Nullable UUID requestedBy;

    /** The worker's claim; set and cleared by {@code ReportTemplateClaims}, read here to fence its writes. */
    @Column(name = "claim_token")
    private @Nullable UUID claimToken;

    @Column(name = "claims", nullable = false)
    private int claims;

    /**
     * The {@code version} a review page reads and sends back. Each new file's row counts its own changes from nought,
     * so the count alone would let a page read before a Replace change, or publish, the new file's reading. Exact while
     * a row changes fewer than 2³² times and a template has fewer than 2²¹ files, which keeps it whole in a JS number.
     */
    public long changeToken() {
        return ((long) versionNo << 32) | getVersion();
    }

    public static ReportTemplateVersion uploaded(ReportTemplate template, int versionNo, String fileName,
                                                 long sizeBytes, String sha256, String originalStorageKey,
                                                 TemplateOutline outline, List<String> fontWarnings,
                                                 UUID requestedBy) {
        ReportTemplateVersion version = new ReportTemplateVersion();
        version.workspaceId = template.getWorkspaceId();
        version.templateId = template.getId();
        version.versionNo = versionNo;
        version.fileName = fileName;
        version.sizeBytes = sizeBytes;
        version.sha256 = sha256;
        version.originalStorageKey = originalStorageKey;
        version.outline = outline;
        version.fontWarnings = List.copyOf(fontWarnings);
        version.requestedBy = requestedBy;
        version.readStatus = TemplateReadStatus.QUEUED;
        return version;
    }

    /** Read as it is, its tags its own: the file is its own tagged copy. */
    public void readByHand(TemplateMapping read) {
        this.mapping = read;
        this.taggedByHand = true;
        this.taggedStorageKey = originalStorageKey;
        this.readStatus = TemplateReadStatus.READ;
        this.readFailure = null;
    }

    public void read(TemplateMapping read, String taggedKey) {
        this.mapping = read;
        this.taggedStorageKey = taggedKey;
        this.readStatus = TemplateReadStatus.READ;
        this.readFailure = null;
        this.claimToken = null;
    }

    /** The admin's change to what fills a part, written again onto a new tagged copy. */
    public void retagged(TemplateMapping changed, String taggedKey) {
        this.mapping = changed;
        this.taggedStorageKey = taggedKey;
    }

    /** Only what the review page changes that the tagged copy does not depend on. */
    public void remapped(TemplateMapping changed) {
        this.mapping = changed;
    }

    public void readAgain(@Nullable String newHint, UUID by) {
        this.hint = newHint;
        this.requestedBy = by;
        this.readStatus = TemplateReadStatus.QUEUED;
        this.readFailure = null;
        this.claimToken = null;
        this.claims = 0;
    }

    public void failed(TemplateReadFailure why) {
        this.readStatus = TemplateReadStatus.FAILED;
        this.readFailure = why;
        this.claimToken = null;
    }

    public boolean isClaimedBy(UUID token) {
        return readStatus == TemplateReadStatus.READING && token.equals(claimToken);
    }

    public boolean isBeingRead() {
        return readStatus == TemplateReadStatus.QUEUED || readStatus == TemplateReadStatus.READING;
    }

    public boolean isRead() {
        return readStatus == TemplateReadStatus.READ;
    }
}
