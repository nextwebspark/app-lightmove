package app.lightmove.api.confidentialreport.model;

/** A print logo as it is kept: where its bytes are, what they are, the name it was uploaded under, and its size. */
public record PrintLogoFile(String storageKey, String contentType, String fileName, int widthPx, int heightPx) {}
