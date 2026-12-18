package app.lightmove.api.publicapi.capability;

import static app.lightmove.api.core.capability.CapabilitySurface.MCP;
import static app.lightmove.api.core.capability.CapabilitySurface.PUBLIC_API;

import app.lightmove.api.candidate.service.CandidateService;
import app.lightmove.api.core.capability.Capabilities;
import app.lightmove.api.core.capability.Capability;
import app.lightmove.api.core.capability.CapabilityCaller;
import app.lightmove.api.core.capability.CapabilityRisk;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.security.apikey.ApiKeyScope;
import app.lightmove.api.core.security.rbac.ProjectAction;
import app.lightmove.api.customcolumn.constant.CustomColumnTarget;
import app.lightmove.api.customcolumn.dto.CustomColumnDto;
import app.lightmove.api.customcolumn.service.CustomColumnService;
import app.lightmove.api.publicapi.dto.PublicColumn;
import app.lightmove.api.publicapi.dto.PublicColumns;
import app.lightmove.api.publicapi.dto.PublicFieldValues;
import app.lightmove.api.publicapi.dto.PublicFieldsSet;
import app.lightmove.api.triagecompany.service.TriageCompanyService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.modulith.NamedInterface;

/**
 * A position's own columns: their definitions read, their values set on companies and executives as the grid's cell
 * edit does. Values are written and never read back here, as the reads have never sent them. A key the position does
 * not define is refused rather than dropped, so a typo is never a silent no-op.
 */
@Capabilities
@RequiredArgsConstructor
@NamedInterface(name = "api", propagate = false)
public class FieldCapabilities {

    public static final String COLUMNS_LIST = "columns.list";
    public static final String CANDIDATE_SET = "candidates.set_fields";
    public static final String COMPANY_SET = "companies.set_fields";

    private final CustomColumnService columns;
    private final CandidateService candidates;
    private final TriageCompanyService companies;

    @Capability(name = COLUMNS_LIST, scope = ApiKeyScope.PROJECTS_READ, action = ProjectAction.WORK_VIEW,
            risk = CapabilityRisk.READ, surfaces = {PUBLIC_API, MCP})
    public PublicColumns list(CapabilityCaller caller, UUID projectId) {
        return new PublicColumns(columns.list(caller.workspaceId(), projectId).columns().stream()
                .map(PublicColumn::of).toList());
    }

    @Capability(name = CANDIDATE_SET, scope = ApiKeyScope.CANDIDATES_WRITE, action = ProjectAction.WORK_EXECUTE,
            risk = CapabilityRisk.UPDATE, surfaces = {PUBLIC_API, MCP})
    public PublicFieldsSet setCandidateFields(CapabilityCaller caller, UUID projectId, UUID candidateId,
                                              PublicFieldValues fields, @Nullable HttpServletRequest origin) {
        Map<String, String> values = definedOnly(projectId, CustomColumnTarget.CANDIDATE, fields);
        candidates.editCustomFields(caller.actorUserId(), caller.workspaceId(), projectId, candidateId, values,
                origin);
        return answered(values);
    }

    @Capability(name = COMPANY_SET, scope = ApiKeyScope.COMPANIES_WRITE, action = ProjectAction.WORK_EXECUTE,
            risk = CapabilityRisk.UPDATE, surfaces = {PUBLIC_API, MCP})
    public PublicFieldsSet setCompanyFields(CapabilityCaller caller, UUID projectId, UUID companyId,
                                            PublicFieldValues fields, @Nullable HttpServletRequest origin) {
        Map<String, String> values = definedOnly(projectId, CustomColumnTarget.COMPANY, fields);
        companies.editCustomFields(caller.actorUserId(), caller.workspaceId(), projectId, companyId, values, origin);
        return answered(values);
    }

    private Map<String, String> definedOnly(UUID projectId, CustomColumnTarget target, PublicFieldValues fields) {
        Set<String> defined = columns.columnsOf(projectId, target).stream().map(CustomColumnDto::fieldKey)
                .collect(Collectors.toSet());
        Map<String, String> unknown = new LinkedHashMap<>();
        fields.values().keySet().stream().filter(key -> !defined.contains(key))
                .forEach(key -> unknown.put("values." + key, "This position has no such " + target.value()
                        + " column"));
        if (!unknown.isEmpty()) {
            throw ApiException.withFields(ErrorCode.VALIDATION_FAILED, unknown);
        }
        // A null in the map clears, as an empty string does.
        Map<String, String> values = new LinkedHashMap<>();
        fields.values().forEach((key, value) -> values.put(key, value == null ? "" : value));
        return values;
    }

    private static PublicFieldsSet answered(Map<String, String> values) {
        List<String> set = values.entrySet().stream().filter(entry -> !entry.getValue().isBlank())
                .map(Map.Entry::getKey).toList();
        List<String> cleared = values.entrySet().stream().filter(entry -> entry.getValue().isBlank())
                .map(Map.Entry::getKey).toList();
        return new PublicFieldsSet(set, cleared);
    }
}
