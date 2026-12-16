package app.lightmove.api.publicapi.capability;

import static app.lightmove.api.core.capability.CapabilitySurface.MCP;
import static app.lightmove.api.core.capability.CapabilitySurface.PUBLIC_API;

import app.lightmove.api.candidate.service.PersonDocumentService;
import app.lightmove.api.candidate.service.PersonRecordService;
import app.lightmove.api.core.capability.Capabilities;
import app.lightmove.api.core.capability.Capability;
import app.lightmove.api.core.capability.CapabilityCaller;
import app.lightmove.api.core.capability.CapabilityRisk;
import app.lightmove.api.core.security.apikey.ApiKeyScope;
import app.lightmove.api.core.security.rbac.ProjectAction;
import app.lightmove.api.publicapi.dto.PublicDocument;
import app.lightmove.api.publicapi.dto.PublicDocumentFiled;
import app.lightmove.api.publicapi.dto.PublicDocuments;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.modulith.NamedInterface;
import org.springframework.web.multipart.MultipartFile;

/**
 * The documents on a position's executives, through the service the drawer uses: its size and type rules, its
 * scanning, a file named like one already filed becoming that document's next version, and a download audited as
 * a CV leaving the app.
 */
@Capabilities
@RequiredArgsConstructor
@NamedInterface(name = "api", propagate = false)
public class DocumentCapabilities {

    public static final String LIST = "documents.list";
    public static final String DOWNLOAD = "documents.download";
    public static final String UPLOAD = "documents.upload";

    private final PersonDocumentService documents;
    private final PersonRecordService records;

    @Capability(name = LIST, scope = ApiKeyScope.DOCUMENTS_READ, action = ProjectAction.WORK_EXECUTE,
            risk = CapabilityRisk.READ, surfaces = {PUBLIC_API, MCP})
    public PublicDocuments list(CapabilityCaller caller, UUID projectId, UUID candidateId) {
        UUID personId = records.personOf(caller.workspaceId(), projectId, candidateId);
        return new PublicDocuments(documents.list(caller.actorUserId(), caller.workspaceId(), personId).stream()
                .map(PublicDocument::of).toList());
    }

    @Capability(name = DOWNLOAD, scope = ApiKeyScope.DOCUMENTS_READ, action = ProjectAction.WORK_EXECUTE,
            risk = CapabilityRisk.READ, surfaces = PUBLIC_API)
    public DocumentFile download(CapabilityCaller caller, UUID projectId, UUID candidateId, UUID documentId,
                                 UUID versionId, @Nullable HttpServletRequest origin) {
        UUID personId = records.personOf(caller.workspaceId(), projectId, candidateId);
        var file = documents.fileOf(caller.actorUserId(), caller.workspaceId(), personId, documentId, versionId, false,
                origin);
        return new DocumentFile(file, documents.open(file));
    }

    @Capability(name = UPLOAD, scope = ApiKeyScope.DOCUMENTS_WRITE, action = ProjectAction.WORK_EXECUTE,
            risk = CapabilityRisk.ADDITIVE, surfaces = PUBLIC_API)
    public PublicDocumentFiled upload(CapabilityCaller caller, UUID projectId, UUID candidateId, MultipartFile file,
                                      @Nullable String category, @Nullable HttpServletRequest origin) {
        UUID personId = records.personOf(caller.workspaceId(), projectId, candidateId);
        var filed = documents.upload(caller.actorUserId(), caller.workspaceId(), personId, projectId, file, category,
                false, origin);
        return new PublicDocumentFiled(filed.outcome(), PublicDocument.of(filed.document()));
    }
}
