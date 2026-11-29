package app.lightmove.api.migration.model;

import java.util.UUID;

/**
 * One instance's hold on a migration's check: the attempt it claimed and the upload it is checking. A check taken
 * again as stale, or a newer upload, moves one or the other, and every write of this check names both, so a check
 * that lost its claim writes nothing.
 */
public record CheckClaim(UUID migrationId, int attempt, UUID uploadId) {
}
