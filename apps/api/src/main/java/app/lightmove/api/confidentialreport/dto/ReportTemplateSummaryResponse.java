package app.lightmove.api.confidentialreport.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * One uploaded template in the Settings list: whether it is published and the default, where reading its file has
 * got to, how many parts it fills and how many wait to be confirmed.
 */
public record ReportTemplateSummaryResponse(UUID id, String name, String status, String language, boolean isDefault,
                                            String readStatus, String readFailure, long filled, long unconfirmed,
                                            String fileName, Instant createdAt, Instant updatedAt) {}
