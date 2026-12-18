package app.lightmove.api.publicapi.capability;

import static app.lightmove.api.core.capability.CapabilitySurface.MCP;
import static app.lightmove.api.core.capability.CapabilitySurface.PUBLIC_API;

import app.lightmove.api.candidate.dto.WritePersonNoteRequest;
import app.lightmove.api.candidate.service.PersonNoteService;
import app.lightmove.api.candidate.service.PersonRecordService;
import app.lightmove.api.candidate.model.NoteViewpoint;
import app.lightmove.api.core.capability.Capabilities;
import app.lightmove.api.core.capability.Capability;
import app.lightmove.api.core.capability.CapabilityCaller;
import app.lightmove.api.core.capability.CapabilityRisk;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.security.apikey.ApiKeyScope;
import app.lightmove.api.core.security.rbac.ProjectAction;
import app.lightmove.api.publicapi.dto.PublicNewNote;
import app.lightmove.api.publicapi.dto.PublicNote;
import app.lightmove.api.publicapi.dto.PublicNotes;
import app.lightmove.api.triagecompany.dto.WriteCompanyNoteRequest;
import app.lightmove.api.triagecompany.service.CompanyNoteService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.modulith.NamedInterface;

/**
 * The notes on a position's companies and executives, through the services the drawers use. Notes are staff work, so
 * each needs {@code WORK_EXECUTE}, as the drawers' routes do. A note is a person's words: a workspace key reads them,
 * and adds one only for a member it names with {@code Uncava-On-Behalf-Of}.
 */
@Capabilities
@RequiredArgsConstructor
@NamedInterface(name = "api", propagate = false)
public class NoteCapabilities {

    public static final String COMPANY_LIST = "companies.notes.list";
    public static final String COMPANY_ADD = "companies.notes.add";
    public static final String CANDIDATE_LIST = "candidates.notes.list";
    public static final String CANDIDATE_ADD = "candidates.notes.add";

    private final CompanyNoteService companyNotes;
    private final PersonNoteService personNotes;
    private final PersonRecordService records;

    @Capability(name = COMPANY_LIST, scope = ApiKeyScope.NOTES_READ, alsoScopes = ApiKeyScope.COMPANIES_READ,
            action = ProjectAction.WORK_EXECUTE, risk = CapabilityRisk.READ, surfaces = {PUBLIC_API, MCP})
    public PublicNotes companyNotes(CapabilityCaller caller, UUID projectId, UUID companyId) {
        return new PublicNotes(companyNotes.list(caller.actorUserId(), caller.workspaceId(), projectId, companyId)
                .stream().map(PublicNote::of).toList());
    }

    @Capability(name = COMPANY_ADD, scope = ApiKeyScope.NOTES_WRITE,
            action = ProjectAction.WORK_EXECUTE, risk = CapabilityRisk.ADDITIVE, surfaces = {PUBLIC_API, MCP})
    public PublicNote addCompanyNote(CapabilityCaller caller, UUID projectId, UUID companyId, PublicNewNote note,
                                     @Nullable HttpServletRequest origin) {
        requireAPerson(caller);
        if (note.forAllPositions() != null) {
            throw ApiException.withField(ErrorCode.VALIDATION_FAILED, "forAllPositions",
                    "A company's note is about this position");
        }
        return PublicNote.of(companyNotes.write(caller.actorUserId(), caller.workspaceId(), projectId, companyId,
                new WriteCompanyNoteRequest(note.kindOrGeneral(), note.body(), null), origin));
    }

    @Capability(name = CANDIDATE_LIST, scope = ApiKeyScope.NOTES_READ, alsoScopes = ApiKeyScope.CANDIDATES_READ,
            action = ProjectAction.WORK_EXECUTE, risk = CapabilityRisk.READ, surfaces = {PUBLIC_API, MCP})
    public PublicNotes candidateNotes(CapabilityCaller caller, UUID projectId, UUID candidateId) {
        UUID personId = records.personOf(caller.workspaceId(), projectId, candidateId);
        return new PublicNotes(personNotes.list(caller.actorUserId(), caller.workspaceId(), personId,
                NoteViewpoint.position(projectId)).stream().map(PublicNote::of).toList());
    }

    @Capability(name = CANDIDATE_ADD, scope = ApiKeyScope.NOTES_WRITE,
            action = ProjectAction.WORK_EXECUTE, risk = CapabilityRisk.ADDITIVE, surfaces = {PUBLIC_API, MCP})
    public PublicNote addCandidateNote(CapabilityCaller caller, UUID projectId, UUID candidateId, PublicNewNote note,
                                       @Nullable HttpServletRequest origin) {
        requireAPerson(caller);
        UUID personId = records.personOf(caller.workspaceId(), projectId, candidateId);
        boolean everyPosition = Boolean.TRUE.equals(note.forAllPositions());
        return PublicNote.of(personNotes.write(caller.actorUserId(), caller.workspaceId(), personId,
                everyPosition ? null : projectId, new WritePersonNoteRequest(note.kindOrGeneral(), note.body(), null,
                        everyPosition, null, null, null, null, null, null), origin));
    }

    /** A note is someone's words; a workspace key acting as itself has nobody to write them as. */
    private static void requireAPerson(CapabilityCaller caller) {
        if (caller.actsForWorkspace()) {
            throw ApiException.of(ErrorCode.API_KEY_ON_BEHALF_OF_REQUIRED);
        }
    }
}
