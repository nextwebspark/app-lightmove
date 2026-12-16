package app.lightmove.api.core.pdf.service;

import java.util.Locale;
import java.util.Set;

/**
 * The fonts the PDF converter draws as themselves or with a metric twin (Carlito for Calibri, Caladea for Cambria,
 * Liberation for Arial, Times New Roman and Courier New); {@code ops/pdf-converter} installs them.
 */
public final class ConvertedFonts {

    private static final Set<String> DRAWN = Set.of("calibri", "carlito", "cambria", "caladea", "arial",
            "helvetica", "liberation sans", "times new roman", "liberation serif", "courier new", "liberation mono",
            "noto sans", "noto serif", "open sans", "poppins", "arbutus slab", "dejavu sans", "dejavu serif",
            "symbol", "wingdings", "wingdings 2", "wingdings 3", "cambria math", "calibri light");

    private ConvertedFonts() {
    }

    public static boolean draws(String font) {
        return DRAWN.contains(font.strip().toLowerCase(Locale.ROOT));
    }
}
