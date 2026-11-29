package app.lightmove.api.report.dto;

/**
 * Disclosed total packages of GCC nationals against executives confirmed as no local national. Each median is null
 * until both sides hold {@code reliableFrom} disclosures: a median of two is their packages, and the strip names them.
 */
public record LocalNationalPayDto(int gccNationals, int notLocalNationals, int reliableFrom, Long gccMedian,
                                  Long notLocalMedian) {}
