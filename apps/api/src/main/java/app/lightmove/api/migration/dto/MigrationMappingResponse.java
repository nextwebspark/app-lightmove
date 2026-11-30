package app.lightmove.api.migration.dto;

import java.util.List;

/** The Map step: each tab's rows, what the firm offers them, and how many rows the dry run still waits on. */
public record MigrationMappingResponse(
        List<MappingRowResponse> fields,
        List<MappingRowResponse> stages,
        List<MappingRowResponse> people,
        List<MappingRowResponse> tags,
        List<MappingStageOption> stageOptions,
        List<MappingMemberOption> memberOptions,
        List<String> tagOptions,
        int mapped,
        int total,
        int left
) {
}
