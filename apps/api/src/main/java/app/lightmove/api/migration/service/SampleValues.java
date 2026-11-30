package app.lightmove.api.migration.service;

import java.util.regex.Pattern;

/**
 * A field's sample, as the Map step shows it: enough to recognise what the field holds, never a whole address or phone
 * number, and never a long text in full.
 */
final class SampleValues {

    static final int MAX_LENGTH = 60;

    private static final Pattern EMAIL = Pattern.compile("^([^@\\s]+)@\\S+$");
    private static final Pattern PHONE = Pattern.compile("^\\+?[\\d\\s().-]{7,}$");

    private SampleValues() {
    }

    static String shortened(String value) {
        String text = value.strip();
        var email = EMAIL.matcher(text);
        if (email.matches()) {
            return email.group(1) + "@…";
        }
        if (PHONE.matcher(text).matches()) {
            String digits = text.replaceAll("\\D", "");
            return "…" + digits.substring(Math.max(0, digits.length() - 4));
        }
        return text.length() > MAX_LENGTH ? text.substring(0, MAX_LENGTH).strip() + "…" : text;
    }
}
