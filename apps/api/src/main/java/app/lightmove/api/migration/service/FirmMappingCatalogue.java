package app.lightmove.api.migration.service;

import app.lightmove.api.candidate.dto.ExitReasonResponse;
import app.lightmove.api.candidate.model.CandidateStatusDefinition;
import app.lightmove.api.candidate.model.PipelineCatalog;
import app.lightmove.api.candidate.repository.CandidateTagRepository;
import app.lightmove.api.candidate.service.CandidatePipelineCatalog;
import app.lightmove.api.candidate.service.ExitReasonService;
import app.lightmove.api.core.security.rbac.WorkspaceAccess;
import app.lightmove.api.core.security.repository.UserRepository;
import app.lightmove.api.core.tenant.WorkspaceScope;
import app.lightmove.api.migration.model.FirmCatalogue;
import app.lightmove.api.migration.model.FirmMember;
import app.lightmove.api.migration.model.FirmReason;
import app.lightmove.api.migration.model.FirmStatus;
import app.lightmove.api.workspace.model.WorkspaceMember;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The firm's own catalogue, read in its scope for the Map step. Reading the pipeline seeds the firm's default one if it
 * has none yet, exactly as the firm's own first look would.
 */
@Service
@RequiredArgsConstructor
public class FirmMappingCatalogue {

    private final CandidatePipelineCatalog pipelines;
    private final ExitReasonService exitReasons;
    private final CandidateTagRepository tags;
    private final WorkspaceAccess access;
    private final UserRepository users;
    private final TransactionTemplate transactions;

    public FirmCatalogue of(UUID firmWorkspaceId) {
        return WorkspaceScope.call(firmWorkspaceId, () -> transactions.execute(status -> read(firmWorkspaceId)));
    }

    private FirmCatalogue read(UUID firmWorkspaceId) {
        PipelineCatalog pipeline = pipelines.catalogOf(firmWorkspaceId);
        List<ExitReasonResponse> reasons = exitReasons.catalog(firmWorkspaceId).reasons().stream()
                .filter(reason -> !reason.retired())
                .toList();
        List<FirmStatus> statuses = pipeline.statuses().stream()
                .filter(status -> !status.isRetired() && !status.getStage().isRetired())
                .map(status -> new FirmStatus(status.getStatusKey(), status.getLabel(), status.getStage().getStageKey(),
                        status.getStage().getLabel(), status.isOutOfProcess(), reasonsAt(status, reasons)))
                .toList();
        List<UUID> staff = access.activeStaff(firmWorkspaceId).stream().map(WorkspaceMember::getUserId).toList();
        List<FirmMember> members = users.findAllById(staff).stream()
                .map(user -> new FirmMember(user.getId(), user.getFullName(), user.getEmail()))
                .sorted(Comparator.comparing(FirmMember::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
        List<String> liveTags = tags.findByWorkspaceIdOrderByLabelAsc(firmWorkspaceId).stream()
                .filter(tag -> !tag.isRetired())
                .map(tag -> tag.getLabel())
                .toList();
        return new FirmCatalogue(statuses, members, liveTags);
    }

    private static List<FirmReason> reasonsAt(CandidateStatusDefinition status, List<ExitReasonResponse> reasons) {
        return reasons.stream()
                .filter(reason -> reason.statusIds().contains(status.getId()))
                .map(reason -> new FirmReason(reason.key(), reason.label()))
                .toList();
    }
}
