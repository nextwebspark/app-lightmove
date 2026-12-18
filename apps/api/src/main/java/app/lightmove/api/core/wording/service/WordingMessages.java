package app.lightmove.api.core.wording.service;

import app.lightmove.api.common.language.constant.Language;
import com.ibm.icu.text.MessageFormat;
import com.ibm.icu.text.MessagePattern;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * A text as an ICU message: {@code {name}} filled for each reader, and {@code {count, plural, …}} and
 * {@code {mode, select, …}} letting a translation choose its own words. Plain {@code {name}} texts read as they always
 * have; an apostrophe quotes only before a brace, so "didn't" stays as written.
 */
public final class WordingMessages {

    private static final Set<MessagePattern.ArgType> ALLOWED_ARGUMENTS = EnumSet.of(
            MessagePattern.ArgType.NONE, MessagePattern.ArgType.PLURAL, MessagePattern.ArgType.SELECT);

    private WordingMessages() {
    }

    /** Whether the text is a message we serve: named arguments only, and no format but plural and select. */
    public static boolean parses(String text) {
        return patternOf(text) != null;
    }

    /** Every argument the text names, those inside a plural's or a select's choices included. */
    public static Set<String> argumentsOf(String text) {
        MessagePattern pattern = patternOf(text);
        if (pattern == null) {
            throw new IllegalArgumentException("Not a message: " + text);
        }
        Set<String> names = new TreeSet<>();
        for (int i = 0; i < pattern.countParts(); i++) {
            MessagePattern.Part part = pattern.getPart(i);
            if (part.getType() == MessagePattern.Part.Type.ARG_NAME) {
                names.add(pattern.getSubstring(part));
            }
        }
        return names;
    }

    /** An argument with no value is left as written, so a missing value shows rather than vanishing. */
    public static String format(String text, Language language, Map<String, ?> values) {
        return new MessageFormat(text, language.formatLocale()).format(values);
    }

    private static MessagePattern patternOf(String text) {
        MessagePattern pattern = new MessagePattern();
        try {
            pattern.parse(text);
        } catch (IllegalArgumentException | IndexOutOfBoundsException notAMessage) {
            return null;
        }
        for (int i = 0; i < pattern.countParts(); i++) {
            MessagePattern.Part part = pattern.getPart(i);
            if (part.getType() == MessagePattern.Part.Type.ARG_NUMBER) {
                return null;
            }
            if (part.getType() == MessagePattern.Part.Type.ARG_START && !ALLOWED_ARGUMENTS.contains(part.getArgType())) {
                return null;
            }
        }
        return pattern;
    }
}
