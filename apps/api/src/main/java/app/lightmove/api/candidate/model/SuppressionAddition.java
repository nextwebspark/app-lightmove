package app.lightmove.api.candidate.model;

import app.lightmove.api.candidate.dto.SuppressionResponse;
import java.util.List;

/**
 * An admin's addition to the suppression list: the entries now holding its keys, how many of them are new, and the
 * people already on file whose profile or address an objection entry now holds.
 */
public record SuppressionAddition(List<SuppressionResponse> entries, int added, List<Person> objectorsOnFile) {
}
