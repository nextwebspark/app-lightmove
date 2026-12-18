package app.lightmove.api.core.wording.service;

import app.lightmove.api.common.language.constant.Language;
import com.ibm.icu.text.MessageFormat;
import com.ibm.icu.text.MessagePattern;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A text as an ICU message: {@code {count, plural, …}} and {@code {mode, select, …}} let a translation choose its own
 * words. An apostrophe quotes only before a brace, so "didn't" stays as written.
 */
public final class WordingMessages {

    private static final Set<MessagePattern.ArgType> ALLOWED_ARGUMENTS = EnumSet.of(
            MessagePattern.ArgType.NONE, MessagePattern.ArgType.PLURAL, MessagePattern.ArgType.SELECT);

    /** Texts are the catalogue's, its translations and published edits: few enough to keep each one's reading. */
    private static final Map<String, Optional<Reading>> READINGS = new ConcurrentHashMap<>();

    private record Reading(Set<String> arguments, boolean choosesWords) {
    }

    private WordingMessages() {
    }

    /** Whether the text is a message we serve: named arguments only, and no format but plural and select. */
    public static boolean parses(String text) {
        return readingOf(text).isPresent();
    }

    /** Whether the text holds a plural or a select: a message only such a text needs to be read as. */
    public static boolean choosesWords(String text) {
        return readingOf(text).map(Reading::choosesWords).orElse(false);
    }

    /** Every argument the text names, those inside a plural's or a select's choices included. */
    public static Set<String> argumentsOf(String text) {
        return readingOf(text).map(Reading::arguments)
                .orElseThrow(() -> new IllegalArgumentException("Not a message: " + text));
    }

    /**
     * An argument with no value, or a null one, is left as written. A plural given a value that is no number throws
     * {@link IllegalArgumentException}.
     */
    public static String format(String text, Language language, Map<String, ?> values) {
        Map<String, Object> present = new HashMap<>();
        values.forEach((name, value) -> {
            if (value != null) {
                present.put(name, value);
            }
        });
        return new MessageFormat(text, language.formatLocale()).format(present);
    }

    private static Optional<Reading> readingOf(String text) {
        return READINGS.computeIfAbsent(text, WordingMessages::read);
    }

    private static Optional<Reading> read(String text) {
        MessagePattern pattern = new MessagePattern();
        try {
            pattern.parse(text);
        } catch (IllegalArgumentException | IndexOutOfBoundsException notAMessage) {
            return Optional.empty();
        }
        Set<String> names = new TreeSet<>();
        boolean choosesWords = false;
        for (int i = 0; i < pattern.countParts(); i++) {
            MessagePattern.Part part = pattern.getPart(i);
            if (part.getType() == MessagePattern.Part.Type.ARG_NUMBER) {
                return Optional.empty();
            }
            if (part.getType() == MessagePattern.Part.Type.ARG_START) {
                if (!ALLOWED_ARGUMENTS.contains(part.getArgType())) {
                    return Optional.empty();
                }
                choosesWords |= part.getArgType() != MessagePattern.ArgType.NONE;
            }
            if (part.getType() == MessagePattern.Part.Type.ARG_NAME) {
                names.add(pattern.getSubstring(part));
            }
        }
        return Optional.of(new Reading(Collections.unmodifiableSet(names), choosesWords));
    }
}
