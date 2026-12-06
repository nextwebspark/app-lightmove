package app.lightmove.api.candidate.model;

import app.lightmove.api.candidate.constant.CandidateSource;
import app.lightmove.api.candidate.constant.ClientHiddenReason;
import app.lightmove.api.core.persistence.model.BaseEntity;
import app.lightmove.api.customcolumn.model.CustomFieldValues;
import app.lightmove.api.triagecompany.constant.TriageCompanyStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.generator.EventType;
import org.hibernate.type.SqlTypes;

/**
 * A {@link Person} on one mandate. The person is the workspace's; status, note, custom-column values and the brief's
 * AI assessment are this row's (V91). {@code companyName} is a write-time snapshot of the employer or company name.
 */
@Entity
@Table(name = "app_lm_project_candidate")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Candidate extends BaseEntity {

    @Column(name = "project_id", nullable = false, updatable = false)
    private UUID projectId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "person_id", nullable = false, updatable = false)
    private Person person;

    /** Null when the person's employer is not one of the mandate's triaged companies. */
    @Column(name = "triage_company_id")
    private UUID triageCompanyId;

    @Column(name = "company_name")
    private String companyName;

    /** Their company was filed into the universe for them rather than already held (V167); Undo of a capture takes it. */
    @Column(name = "company_filed_for_them", nullable = false)
    private boolean companyFiledForThem;

    /**
     * The Companies stage this person is listed under (V150): their company's when filed or remapped, then their
     * own, so moving one executive at a company leaves the colleagues where they stand.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "triage_status", nullable = false, length = 16)
    private TriageCompanyStatus triageStatus = TriageCompanyStatus.IN_UNIVERSE;

    /** The one fact this row holds about where they stand; the stage is read through it (V131). */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "status_id", nullable = false)
    private CandidateStatusDefinition status;

    @Column(name = "status_changed_at", nullable = false)
    private Instant statusChangedAt;

    /**
     * Values for this project's CANDIDATE custom columns, keyed by the column's {@code field_key}.
     * The columns are the mandate's, so their values are too.
     */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "custom_fields", nullable = false)
    private CustomFieldValues customFields = CustomFieldValues.empty();

    /** The door this mandate got the person through; the person keeps the first. */
    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 16, updatable = false)
    private CandidateSource source;

    /** The profile page the plugin read this from. Null for every other source. */
    @Column(name = "source_url", updatable = false)
    private String sourceUrl;

    @Column(name = "added_by", nullable = false, updatable = false)
    private UUID addedBy;

    /**
     * Where the Pipeline page's manual order puts them within their stage (V132). Fractional, so a drag
     * writes the one row moved; null until anyone drags them, which sorts after every ranked row.
     */
    @Column(name = "pipeline_rank")
    private BigDecimal pipelineRank;

    /** False hides them from a client seat on every read it can reach; staff always see them (V132). */
    @Column(name = "client_visible", nullable = false)
    private boolean clientVisible = true;

    /**
     * Why a client seat cannot see them whatever {@link #clientVisible} says (V246, #1488): written by the database
     * from the person's restriction or objection and their answer on this position (V280), never by the application.
     */
    @Enumerated(EnumType.STRING)
    @Generated(event = {EventType.INSERT, EventType.UPDATE})
    @Column(name = "client_hidden_reason")
    private ClientHiddenReason clientHiddenReason;

    /** V246's generated column every client read filters on: staff's switch and no reason to hide them. */
    @Generated(event = {EventType.INSERT, EventType.UPDATE})
    @Column(name = "shown_to_client")
    private boolean shownToClient;

    /** Why they left (V228), held only while their status is out of process. Staff-only: never on a client's read. */
    @Column(name = "exit_reason_id")
    private UUID exitReasonId;

    @Column(name = "exit_note", length = 500)
    private String exitNote;

    @Column(name = "exit_reason_set_at")
    private Instant exitReasonSetAt;

    @Column(name = "exit_reason_set_by")
    private UUID exitReasonSetBy;

    public static Candidate mapped(UUID projectId, UUID addedBy, UUID triageCompanyId,
                                   TriageCompanyStatus companyStatus, Person person,
                                   CandidateSource source, CandidateStatusDefinition status,
                                   CandidateDetails details) {
        Candidate candidate = new Candidate();
        candidate.status = status;
        candidate.statusChangedAt = Instant.now();
        candidate.projectId = projectId;
        candidate.addedBy = addedBy;
        candidate.person = person;
        candidate.source = source;
        candidate.sourceUrl = details.sourceUrl();
        candidate.triageCompanyId = triageCompanyId;
        candidate.triageStatus = companyStatus;
        candidate.describe(details);
        return candidate;
    }

    /**
     * Someone the workspace already holds, added to a mandate from the Candidates page: at the catalog's
     * starting status, by hand, and at no company until their employer is filed.
     */
    public static Candidate mappedFromPool(UUID projectId, UUID addedBy, Person person,
                                           CandidateStatusDefinition startingStatus) {
        Candidate candidate = new Candidate();
        candidate.projectId = projectId;
        candidate.addedBy = addedBy;
        candidate.person = person;
        candidate.source = CandidateSource.MANUAL;
        candidate.status = startingStatus;
        candidate.statusChangedAt = Instant.now();
        return candidate;
    }

    /** The mandate's half of a save: where the person works for this mandate. */
    public void describe(CandidateDetails details) {
        this.companyName = details.employerName();
    }

    /**
     * Replaces the whole bag: {@code CustomColumnService.applyTo} has already merged it, and an
     * entity with a second opinion about which keys are real would be a second place to get it wrong.
     */
    public void describeCustomFields(CustomFieldValues values) {
        this.customFields = values == null ? CustomFieldValues.empty() : values;
    }

    /** Answers whether anything changed; a move to the status already held keeps its date. */
    public boolean moveTo(CandidateStatusDefinition newStatus) {
        if (status != null && status.getId().equals(newStatus.getId())) {
            return false;
        }
        this.status = newStatus;
        this.statusChangedAt = Instant.now();
        // A reason answers why they left by one way out; any move makes it stale, so the mover gives it afresh.
        clearExitReason();
        return true;
    }

    /** Answers whether anything changed. A blank note is no note. */
    public boolean giveExitReason(UUID reasonId, String note, UUID givenBy) {
        String keptNote = note == null || note.isBlank() ? null : note.strip();
        if (Objects.equals(exitReasonId, reasonId) && Objects.equals(exitNote, keptNote)) {
            return false;
        }
        this.exitReasonId = reasonId;
        this.exitNote = keptNote;
        this.exitReasonSetAt = Instant.now();
        this.exitReasonSetBy = givenBy;
        return true;
    }

    /** {@link #giveExitReason} for a door that may have asked for none. */
    public void giveExitReasonIfAny(ExitReason reason, String note, UUID givenBy) {
        if (reason != null) {
            giveExitReason(reason.getId(), note, givenBy);
        }
    }

    private void clearExitReason() {
        this.exitReasonId = null;
        this.exitNote = null;
        this.exitReasonSetAt = null;
        this.exitReasonSetBy = null;
    }

    public void rankAt(BigDecimal newRank) {
        this.pipelineRank = newRank;
    }

    /** Answers whether anything changed. */
    public boolean showToClient(boolean visible) {
        boolean changed = clientVisible != visible;
        this.clientVisible = visible;
        return changed;
    }

    /**
     * Moves the person to another of the mandate's companies, or off the universe altogether. A new company lends
     * them its stage; staying at the same one keeps the stage they were moved to.
     */
    public void remapTo(UUID newTriageCompanyId, TriageCompanyStatus newCompanyStatus) {
        if (!Objects.equals(triageCompanyId, newTriageCompanyId)) {
            this.triageStatus = newCompanyStatus;
            this.companyFiledForThem = false;
        }
        this.triageCompanyId = newTriageCompanyId;
    }

    /**
     * Research resolved the employer into one of the mandate's companies — map, snapshot and stage it.
     * {@code filedForThem} when that company was filed for this person rather than already held.
     */
    public void employBy(UUID resolvedTriageCompanyId, String resolvedEmployerName,
                         TriageCompanyStatus resolvedCompanyStatus, boolean filedForThem) {
        remapTo(resolvedTriageCompanyId, resolvedCompanyStatus);
        this.companyName = resolvedEmployerName;
        this.companyFiledForThem = filedForThem;
    }

    /** The company they are mapped at was renamed; the snapshot is that company's name, so it follows. */
    public void followCompanyRename(String renamedTo) {
        if (triageCompanyId != null) {
            this.companyName = renamedTo;
        }
    }

    /** Someone chose their company on its own account, so taking them back off the mandate leaves it. */
    public void keepCompany() {
        this.companyFiledForThem = false;
    }

    /** Answers whether anything changed. Only this person moves; their company and its other people stay. */
    public boolean moveToStage(TriageCompanyStatus newTriageStatus) {
        boolean changed = triageStatus != newTriageStatus;
        this.triageStatus = newTriageStatus;
        return changed;
    }

    /**
     * Research named an employer and this mandate records none: take it. A mapped row's name is the
     * triage snapshot and is never overwritten.
     */
    public void adoptEmployer(String researchedEmployerName) {
        if (triageCompanyId == null && companyName == null) {
            companyName = researchedEmployerName;
        }
    }
}
