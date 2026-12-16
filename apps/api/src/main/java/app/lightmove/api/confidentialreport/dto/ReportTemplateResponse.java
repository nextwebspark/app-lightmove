package app.lightmove.api.confidentialreport.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * An uploaded template as the field review page shows it: its file and where reading it got to, the template's own
 * sections each with its parts, repeats and places offering two layouts, the rating scale, the template's own example
 * text no part fills ({@code leftovers}), and what any part can be filled with ({@code fields}). {@code version} is what a change sends back: a change read against another is stale.
 */
public record ReportTemplateResponse(UUID id, String name, String status, String language, boolean isDefault,
                                     long version, int versionNo, String fileName, String readStatus,
                                     String readFailure, String hint, boolean taggedByHand, boolean standardTags,
                                     List<String> fontWarnings, List<String> defaultAttachments, long filled,
                                     long unconfirmed, List<TemplateSectionResponse> sections,
                                     TemplateRatingResponse rating, List<TemplateLeftoverResponse> leftovers,
                                     List<TemplateFieldResponse> fields,
                                     Instant updatedAt) {}
