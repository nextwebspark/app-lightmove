package app.lightmove.api.migration.model;

import java.util.List;
import java.util.Map;

/** What the Map step reads of a migration's staging: the values to map, and how many records hold each. */
public record StagedSource(
        List<SourceValueCount> statuses,
        List<StagedUser> users,
        Map<String, Long> notesByAuthor,
        Map<String, Long> tasksByAssignee,
        List<StagedTag> tags,
        Map<String, Long> peopleByTag,
        List<SourceValueCount> fields,
        int fieldsNotShown,
        Map<String, List<String>> fieldSamples
) {
}
