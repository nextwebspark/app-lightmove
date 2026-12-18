package app.lightmove.api.workspace.model;

import app.lightmove.api.common.constant.DefaultCurrency;
import app.lightmove.api.common.location.service.Currencies;
import app.lightmove.api.common.persona.model.HiringPersona;
import app.lightmove.api.common.persona.model.PersonaSeed;
import app.lightmove.api.common.time.constant.DateFormatStyle;
import app.lightmove.api.common.time.constant.TimeFormatStyle;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.persistence.model.BaseEntity;
import app.lightmove.api.workspace.constant.CalendarSync;
import app.lightmove.api.workspace.constant.WorkspaceMode;
import app.lightmove.api.workspace.constant.WorkspaceStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * The tenant. Every piece of business data in LightMove hangs off exactly one of these, and every
 * workspace-scoped query filters on its id.
 */
@Entity
@Table(name = "app_lm_workspace")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Workspace extends BaseEntity {

    public static final int DEFAULT_RECENTLY_APPROACHED_DAYS = 90;
    public static final int MAX_RECENTLY_APPROACHED_DAYS = 365;
    public static final String SANDBOX_SUFFIX = " (sandbox)";
    private static final int MAX_SANDBOX_FIRM_NAME = 160 - SANDBOX_SUFFIX.length();

    @Setter
    @Column(nullable = false, length = 160)
    private String name;

    /** Appears in URLs (lightmove.app/w/{slug}). Unique, case-insensitive (citext). */
    @Column(nullable = false, unique = true)
    private String slug;

    /** The creator's email domain. Not unique: one firm may run several workspaces. */
    @Column(name = "email_domain", nullable = false, updatable = false)
    private String emailDomain;

    /** One or two characters for the sidebar avatar. */
    @Setter
    @Column(name = "logo_mark", length = 4)
    private String logoMark;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private WorkspaceMode mode;

    @Enumerated(EnumType.STRING)
    @Column(name = "calendar_sync", nullable = false, length = 16)
    private CalendarSync calendarSync = CalendarSync.RECALL;

    /** #922's switches (V216): on for a new workspace (V279) until an admin turns one off. */
    @Column(name = "ai_draft_assessments", nullable = false)
    private boolean aiDraftAssessments = true;

    @Column(name = "ai_enrich_automatically", nullable = false)
    private boolean aiEnrichAutomatically = true;

    /** How far back a teammate's approach warns before outreach (V222); 0 turns the warning off. */
    @Column(name = "recently_approached_days", nullable = false)
    private int recentlyApproachedDays = DEFAULT_RECENTLY_APPROACHED_DAYS;

    /** The universe row this firm was picked as at signup; null for a firm typed in by hand (V68). */
    @Column(name = "apollo_account_id")
    private String apolloAccountId;

    @Column(name = "company_industry")
    private String companyIndustry;

    @Column(name = "company_city")
    private String companyCity;

    @Column(name = "company_country")
    private String companyCountry;

    @Column(name = "company_website")
    private String companyWebsite;

    @Column(name = "company_linkedin_url")
    private String companyLinkedinUrl;

    @Column(name = "logo_url")
    private String logoUrl;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "persona", nullable = false)
    private HiringPersona persona = HiringPersona.empty();

    @Setter
    @Column(name = "default_region", nullable = false, length = 32)
    private String defaultRegion = "GCC";

    @Setter
    @Column(name = "default_currency", nullable = false, length = 8)
    private String defaultCurrency = DefaultCurrency.CODE;

    @Column(nullable = false, length = 32)
    private String plan = "FREE";

    /** Null is the country's; read through {@code DateTimePreferenceService}, never alone (V211). */
    @Column(name = "time_zone", length = 64)
    private String timeZone;

    /** Null is English; read through {@code LanguagePreferenceService}, never alone (V289). */
    @Column(length = 16)
    private String language;

    /** Null is the standard {@link DateFormatStyle#STANDARD}. */
    @Enumerated(EnumType.STRING)
    @Column(name = "date_format", length = 16)
    private DateFormatStyle dateFormat;

    /** Null is the standard {@link TimeFormatStyle#STANDARD}. */
    @Enumerated(EnumType.STRING)
    @Column(name = "time_format", length = 4)
    private TimeFormatStyle timeFormat;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private WorkspaceStatus status = WorkspaceStatus.ACTIVE;

    /** Whether personal keys holding a write scope may change data through the public API (V250). */
    @Column(name = "public_api_writes_allowed", nullable = false)
    private boolean publicApiWritesAllowed;

    /** Whether AI apps connected over MCP may change data (V250). */
    @Column(name = "mcp_writes_allowed", nullable = false)
    private boolean mcpWritesAllowed;

    /** Whether Find email and Find phone may run (V271). */
    @Column(name = "contact_lookup_enabled", nullable = false)
    private boolean contactLookupEnabled = true;

    /** Whether the daily pass erases this workspace's never-contacted without review (V282); off unless an admin chose. */
    @Column(name = "never_contacted_auto_erase", nullable = false)
    private boolean neverContactedAutoErase;

    @Column(name = "created_by", nullable = false)
    private UUID createdBy;

    /** The firm's live workspace, on a migration's sandbox (V266); null on every other. */
    @Column(name = "sandbox_for", updatable = false)
    private UUID sandboxFor;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @Column(name = "deleted_by")
    private UUID deletedBy;

    /** When {@code WorkspacePurge} may delete everything; Uncava can restore the workspace until it starts. */
    @Column(name = "purge_after")
    private Instant purgeAfter;

    /** Who the deletion certificate goes to; cleared by the purge once it is sent. */
    @Column(name = "purge_notice_email")
    private String purgeNoticeEmail;

    /** Written by the purge's own SQL alone, so a save of this entity never puts back what it claimed. */
    @Column(name = "purge_started_at", insertable = false, updatable = false)
    private Instant purgeStartedAt;

    @Column(name = "purged_at", insertable = false, updatable = false)
    private Instant purgedAt;

    /**
     * The data processing agreement accepted for the firm (#928): by the founder, or by an admin once a version the
     * workspace never accepted is published (#1332, B18). Null where none was ever asked; earlier versions are in the
     * audit trail.
     */
    @Column(name = "dpa_accepted_at")
    private Instant dpaAcceptedAt;

    @Column(name = "dpa_version", length = 32)
    private String dpaVersion;

    @Column(name = "dpa_accepted_by")
    private UUID dpaAcceptedBy;

    public static Workspace create(String name, String slug, String emailDomain, UUID createdBy,
                                   WorkspaceMode mode, WorkspaceCompany company) {
        Workspace workspace = new Workspace();
        workspace.name = name;
        workspace.slug = slug;
        workspace.emailDomain = emailDomain.toLowerCase(Locale.ROOT);
        workspace.createdBy = createdBy;
        workspace.mode = Objects.requireNonNull(mode, "mode");
        workspace.logoMark = deriveLogoMark(name);
        workspace.identifyAs(company);
        workspace.persona = HiringPersona.seededFrom(seedOf(company));
        workspace.defaultCurrency = Currencies.startingCurrencyFor(company == null ? null : company.country());
        return workspace;
    }

    /**
     * A migration's sandbox: the firm's name, domain, mode and company, founded by the migration's own account. It
     * holds the dry run's data alone, and the firm's reviewers are invited into it.
     */
    public static Workspace sandboxOf(Workspace firm, String slug, UUID foundedBy) {
        String name = firm.name.length() > MAX_SANDBOX_FIRM_NAME
                ? firm.name.substring(0, MAX_SANDBOX_FIRM_NAME).strip() : firm.name;
        Workspace sandbox = create(name + SANDBOX_SUFFIX, slug, firm.emailDomain, foundedBy, firm.mode,
                firm.getCompany());
        sandbox.sandboxFor = firm.getId();
        return sandbox;
    }

    public boolean isSandbox() {
        return sandboxFor != null;
    }

    /** A migration's sandbox holds the firm's own data under the firm's agreement, so it is never asked itself. */
    public boolean owesDpaAcceptance(String currentVersion) {
        return currentVersion != null && !isSandbox() && !currentVersion.equals(dpaVersion);
    }

    /** At founding, or an admin accepting a version the workspace has not (#1332); always through an audited path. */
    public void recordDpaAcceptance(String version, UUID acceptedBy, Instant acceptedAt) {
        this.dpaVersion = Objects.requireNonNull(version, "version");
        this.dpaAcceptedBy = acceptedBy;
        this.dpaAcceptedAt = acceptedAt;
    }

    /** Never the slug (in URLs) or the email domain: a workspace can be re-described, not re-identified. */
    public void describe(String name, WorkspaceCompany company) {
        this.name = name;
        this.logoMark = deriveLogoMark(name);
        this.persona = persona.refiledFrom(seedOf(getCompany()), seedOf(company));
        identifyAs(company);
    }

    /** The one write of the mode after creation, so every switch passes the audited path that calls it. */
    public void changeMode(WorkspaceMode mode) {
        this.mode = Objects.requireNonNull(mode, "mode");
    }

    /** The one write of the calendar sync, so every switch passes the audited path that calls it. */
    public void changeCalendarSync(CalendarSync calendarSync) {
        this.calendarSync = Objects.requireNonNull(calendarSync, "calendarSync");
    }

    public WorkspaceAiControls getAiControls() {
        return new WorkspaceAiControls(aiDraftAssessments, aiEnrichAutomatically);
    }

    /** The one write of the external-write switches, so every change passes the audited path that calls it. */
    public void changeExternalWrites(boolean publicApi, boolean mcp) {
        this.publicApiWritesAllowed = publicApi;
        this.mcpWritesAllowed = mcp;
    }

    /** The one write of the contact lookup switch, so every change passes the audited path that calls it. */
    public void changeContactLookup(boolean enabled) {
        this.contactLookupEnabled = enabled;
    }

    /** The one write of the never-contacted switch, so every change passes the audited path that calls it. */
    public void changeNeverContactedAutoErase(boolean enabled) {
        this.neverContactedAutoErase = enabled;
    }

    /** The one write of the AI switches, so every change passes the audited path that calls it. */
    public void changeAiControls(WorkspaceAiControls controls) {
        Objects.requireNonNull(controls, "controls");
        this.aiDraftAssessments = controls.draftAssessments();
        this.aiEnrichAutomatically = controls.enrichAutomatically();
    }

    /** The one write of the recently approached window, so every change passes the audited path that calls it. */
    public void changeRecentlyApproachedDays(int days) {
        if (days < 0 || days > MAX_RECENTLY_APPROACHED_DAYS) {
            throw new IllegalArgumentException("recentlyApproachedDays out of range");
        }
        this.recentlyApproachedDays = days;
    }

    /** The one write of the date and time settings, so every change passes the audited path that calls it. */
    public void changeDateTime(String timeZone, DateFormatStyle dateFormat, TimeFormatStyle timeFormat) {
        this.timeZone = timeZone;
        this.dateFormat = dateFormat;
        this.timeFormat = timeFormat;
    }

    public void changeLanguage(String language) {
        this.language = language;
    }

    public void describePersona(HiringPersona persona) {
        this.persona = persona == null ? HiringPersona.empty() : persona;
    }

    /** Null when the firm was typed in by hand rather than picked from the universe. */
    public WorkspaceCompany getCompany() {
        if (apolloAccountId == null) {
            return null;
        }
        return new WorkspaceCompany(apolloAccountId, companyIndustry, companyCity, companyCountry,
                companyWebsite, companyLinkedinUrl, logoUrl);
    }

    /** A null company clears the whole snapshot: a typed name must not keep another firm's logo. */
    private void identifyAs(WorkspaceCompany company) {
        this.apolloAccountId = company == null ? null : company.apolloAccountId();
        this.companyIndustry = company == null ? null : company.industry();
        this.companyCity = company == null ? null : company.city();
        this.companyCountry = company == null ? null : company.country();
        this.companyWebsite = company == null ? null : company.website();
        this.companyLinkedinUrl = company == null ? null : company.linkedinUrl();
        this.logoUrl = company == null ? null : company.logoUrl();
    }

    /** Settings → General: re-files the company snapshot and the persona's sectors and country; identity stays. */
    public void applySettings(String name, WorkspaceCompany company, String defaultRegion, String defaultCurrency) {
        this.name = name;
        this.logoMark = deriveLogoMark(name);
        this.persona = persona.refiledFrom(seedOf(getCompany()), seedOf(company));
        identifyAs(company);
        if (defaultRegion != null) {
            this.defaultRegion = defaultRegion;
        }
        if (defaultCurrency != null) {
            this.defaultCurrency = defaultCurrency;
        }
    }

    /**
     * Access ends now and everything goes after the grace period. The row stays for good: the audit trail and the
     * billing records reference it, so the purge leaves it a tombstone rather than deleting it.
     */
    public void delete(UUID actorId, Instant now, Duration grace, String noticeEmail) {
        if (status == WorkspaceStatus.DELETED) {
            throw new ApiException(ErrorCode.CONFLICT, "Workspace is already deleted");
        }
        this.status = WorkspaceStatus.DELETED;
        this.deletedAt = now;
        this.deletedBy = actorId;
        this.purgeAfter = now.plus(grace);
        this.purgeNoticeEmail = noticeEmail;
    }

    /** Only within the grace period: once the purge has begun some of it is already gone. */
    public void restore() {
        if (status != WorkspaceStatus.DELETED || purgeStartedAt != null) {
            throw new ApiException(ErrorCode.WORKSPACE_NOT_RESTORABLE,
                    "Workspace " + getId() + " is " + status + ", purge started " + purgeStartedAt);
        }
        this.status = WorkspaceStatus.ACTIVE;
        this.deletedAt = null;
        this.deletedBy = null;
        this.purgeAfter = null;
        this.purgeNoticeEmail = null;
    }

    public boolean isDeleted() {
        return status == WorkspaceStatus.DELETED;
    }

    private static PersonaSeed seedOf(WorkspaceCompany company) {
        return company == null ? null : company.personaSeed();
    }

    /** First letter of the name, upper-cased. */
    private static String deriveLogoMark(String name) {
        String trimmed = name == null ? "" : name.trim();
        return trimmed.isEmpty() ? "?" : trimmed.substring(0, 1).toUpperCase(Locale.ROOT);
    }
}
