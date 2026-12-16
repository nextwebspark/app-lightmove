package app.lightmove.api.report.dto;

/** Executives by local-national status as the team confirmed it; {@code notConfirmed} is counted on neither side. */
public record LocalNationalSplitDto(int uaeNationals, int ksaNationals, int otherGccNationals, int notLocalNationals,
                                    int notConfirmed) {}
