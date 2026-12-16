package app.lightmove.api.report.dto;

/**
 * A mandate's talent mapping report, aggregated live at read time; nothing is stored.
 *
 * @param aiAssisted a person decided on an AI draft on an assessment of the position — the footer's AI-assisted line
 *                   (#1469). The one thing a client seat learns of any assessment: that one was drafted with AI and
 *                   confirmed, never a score, a section or who
 */
public record ReportResponse(
        ReportHeadDto head,
        MappingProgressDto progress,
        MarketShapeDto market,
        RemunerationDto remuneration,
        DiversityDto diversity,
        boolean aiAssisted
) {}
