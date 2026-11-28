package app.lightmove.api.confidentialreport.dto;

/** The print logo as kept: the name it was uploaded under, its size, and whether it is too narrow to print sharp. */
public record ReportPrintLogoResponse(String fileName, String contentType, int widthPx, int heightPx,
                                      boolean belowPrintWidth) {}
