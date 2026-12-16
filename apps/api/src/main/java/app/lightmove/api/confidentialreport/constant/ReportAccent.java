package app.lightmove.api.confidentialreport.constant;

import java.util.Locale;
import java.util.regex.Pattern;

/** The accent colour of the Standard template: a {@code #RRGGBB}, a neutral dark until a workspace picks its own. */
public final class ReportAccent {

    public static final String DEFAULT = "#1F2A37";
    public static final Pattern FORMAT = Pattern.compile("#[0-9A-F]{6}");

    private ReportAccent() {
    }

    /** {@code 0f5c63} or {@code #0F5C63} as {@code #0F5C63}; anything else is refused before it gets here. */
    public static String normalised(String hex) {
        String digits = hex.startsWith("#") ? hex.substring(1) : hex;
        return "#" + digits.toUpperCase(Locale.ROOT);
    }
}
