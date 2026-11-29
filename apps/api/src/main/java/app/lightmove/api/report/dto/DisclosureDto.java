package app.lightmove.api.report.dto;

import java.util.UUID;

/**
 * One executive's disclosed package, annual, in the report's currency. {@code fixed} is base plus
 * allowances; {@code totalPackage} adds bonus and long-term incentive. It names the executive, so it carries none of
 * their background: pay by local-national status is {@link LocalNationalPayDto}'s aggregate.
 */
public record DisclosureDto(UUID id, String fullName, String company, String title, String country,
                            String status, String statusLabel, long fixed, long totalPackage) {}
