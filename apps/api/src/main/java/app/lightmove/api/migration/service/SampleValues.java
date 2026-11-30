package app.lightmove.api.migration.service;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A field's sample, as the Map step shows it: enough to recognise what the field holds, never an address or a phone
 * number in full, wherever in the text they sit, and never a long text in full. A date or a short number is not a phone.
 */
final class SampleValues {

    static final int MAX_LENGTH = 60;
    static final int PHONE_DIGITS = 9;

    private static final Pattern EMAIL = Pattern.compile("([A-Za-z0-9._%+-]+)@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");
    private static final Pattern NUMBER_RUN = Pattern.compile("\\+?\\d[\\d\\s().-]*\\d");

    private SampleValues() {
    }

    static String shortened(String value) {
        String text = EMAIL.matcher(value.strip()).replaceAll(match -> Matcher.quoteReplacement(match.group(1) + "@…"));
        text = NUMBER_RUN.matcher(text).replaceAll(match -> {
            String digits = match.group().replaceAll("\\D", "");
            return digits.length() < PHONE_DIGITS ? Matcher.quoteReplacement(match.group())
                    : "…" + digits.substring(digits.length() - 4);
        });
        return text.length() > MAX_LENGTH ? text.substring(0, MAX_LENGTH).strip() + "…" : text;
    }
}
