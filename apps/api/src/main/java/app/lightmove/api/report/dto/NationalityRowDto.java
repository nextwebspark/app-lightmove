package app.lightmove.api.report.dto;

/**
 * One citizenship's headcount. {@code countryCode} is null on the folded row, which stands for {@code countries}
 * countries each too small to name.
 */
public record NationalityRowDto(String countryCode, String nationality, int total, boolean folded, int countries) {}
