package app.lightmove.api.confidentialreport.model;

import app.lightmove.api.candidate.constant.PersonDocumentCategory;
import app.lightmove.api.confidentialreport.constant.ReportAccent;
import app.lightmove.api.core.persistence.model.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.jspecify.annotations.Nullable;

/**
 * A workspace's branding of the Standard template (V262) and the documents a new draft attaches (V264); the defaults
 * until an admin first saves it.
 */
@Entity
@Table(name = "app_lm_report_settings")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ReportSettings extends BaseEntity {

    @Column(name = "workspace_id", nullable = false, updatable = false)
    private UUID workspaceId;

    @Column(name = "accent_colour", nullable = false, length = 7)
    private String accentColour;

    @Column(name = "show_credit_line", nullable = false)
    private boolean showCreditLine;

    @Column(name = "print_logo_storage_key")
    private @Nullable String printLogoStorageKey;

    @Column(name = "print_logo_content_type", length = 16)
    private @Nullable String printLogoContentType;

    @Column(name = "print_logo_file_name")
    private @Nullable String printLogoFileName;

    @Column(name = "print_logo_width_px")
    private @Nullable Integer printLogoWidthPx;

    @Column(name = "print_logo_height_px")
    private @Nullable Integer printLogoHeightPx;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "default_attachments", nullable = false, columnDefinition = "jsonb")
    private List<PersonDocumentCategory> defaultAttachments;

    /** The uploaded template a new report starts in (V266); none is Standard. */
    @Column(name = "default_template_id")
    private @Nullable UUID defaultTemplateId;

    public static ReportSettings defaultsFor(UUID workspaceId) {
        ReportSettings settings = new ReportSettings();
        settings.workspaceId = workspaceId;
        settings.accentColour = ReportAccent.DEFAULT;
        settings.showCreditLine = true;
        settings.defaultAttachments = List.of(PersonDocumentCategory.CV);
        return settings;
    }

    /** In the order the categories are declared, whatever order they were ticked in. */
    public Set<PersonDocumentCategory> attachedByDefault() {
        return inDeclaredOrder(defaultAttachments);
    }

    public void attachByDefault(Set<PersonDocumentCategory> categories) {
        this.defaultAttachments = List.copyOf(inDeclaredOrder(categories));
    }

    public void startIn(@Nullable UUID templateId) {
        this.defaultTemplateId = templateId;
    }

    public void brand(String accentColour, boolean showCreditLine) {
        this.accentColour = accentColour;
        this.showCreditLine = showCreditLine;
    }

    /** Takes {@code logo} as the print logo, answering the storage key of the one it replaces. */
    public Optional<String> usePrintLogo(PrintLogoFile logo) {
        Optional<String> replaced = Optional.ofNullable(printLogoStorageKey);
        printLogoStorageKey = logo.storageKey();
        printLogoContentType = logo.contentType();
        printLogoFileName = logo.fileName();
        printLogoWidthPx = logo.widthPx();
        printLogoHeightPx = logo.heightPx();
        return replaced;
    }

    /** Goes back to the workspace logo, answering the storage key of the print logo dropped. */
    public Optional<String> dropPrintLogo() {
        Optional<String> dropped = Optional.ofNullable(printLogoStorageKey);
        printLogoStorageKey = null;
        printLogoContentType = null;
        printLogoFileName = null;
        printLogoWidthPx = null;
        printLogoHeightPx = null;
        return dropped;
    }

    public Optional<PrintLogoFile> printLogo() {
        if (printLogoStorageKey == null) {
            return Optional.empty();
        }
        return Optional.of(new PrintLogoFile(printLogoStorageKey, printLogoContentType, printLogoFileName,
                printLogoWidthPx, printLogoHeightPx));
    }

    private static Set<PersonDocumentCategory> inDeclaredOrder(Collection<PersonDocumentCategory> categories) {
        Set<PersonDocumentCategory> ordered = EnumSet.noneOf(PersonDocumentCategory.class);
        ordered.addAll(categories);
        return ordered;
    }
}
