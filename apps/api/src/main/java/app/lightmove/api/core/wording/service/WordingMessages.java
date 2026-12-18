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
import java.util.regex.Pattern;

/**
 * A text as an ICU message: {@code {count, plural, …}} and {@code {mode, select, …}} let a translation choose its own
 * words. An apostrophe quotes only before a brace, so "didn't" stays as written.
 */
public final class WordingMessages {

    private static final Set<MessagePattern.ArgType> ALLOWED_ARGUMENTS = EnumSet.of(
            MessagePattern.ArgType.NONE, MessagePattern.ArgType.PLURAL, MessagePattern.ArgType.SELECT);

    /** Texts are the catalogue's, its translations and published edits; a draft only passes through, so it is capped. */
    private static final Map<String, Optional<Reading>> READINGS = new ConcurrentHashMap<>();
    private static final int MAX_READINGS = 20_000;

    /** In a message, a straight apostrophe before a brace, a {@code #} or a bar quotes it: {@code l'{name}} loses its name. */
    private static final Pattern QUOTING_APOSTROPHE = Pattern.compile("(?<!')'(?=[{}#|])");

    private record Reading(Set<String> arguments, boolean choosesWords) {
    }

    private WordingMessages() {
    }

    /** Whether the text is a message we serve: named arguments only, and no format but plural and select. */
    public static boolean parses(String text) {
        return readingOf(text).isPresent();
    }

    /** Whether a message's apostrophe quotes what follows it, which a translation must write as ’ or {@code ''}. */
    public static boolean quotesSyntax(String text) {
        return QUOTING_APOSTROPHE.matcher(text).find();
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
        if (READINGS.size() > MAX_READINGS) {
            READINGS.clear();
        }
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
