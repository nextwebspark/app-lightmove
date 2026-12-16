package app.lightmove.api.report.dto;

/**
 * Disclosed total packages of GCC nationals against executives confirmed as no local national, for staff only: the
 * disclosures name everyone, so a median of an odd count is one named person's package. Each median is null until
 * both sides hold {@code reliableFrom} disclosures.
 */
public record LocalNationalPayDto(int gccNationals, int notLocalNationals, int reliableFrom, Long gccMedian,
                                  Long notLocalMedian) {}
