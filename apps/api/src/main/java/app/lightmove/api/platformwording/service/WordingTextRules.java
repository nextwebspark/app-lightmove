package app.lightmove.api.platformwording.service;

import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.wording.model.WordingEntry;
import app.lightmove.api.core.wording.service.WordingCatalogue;
import app.lightmove.api.core.wording.service.WordingPlaceholders;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * What an edit of a text must keep, so no reader is shown a broken sentence or something a vendor's name: the shipped
 * text's placeholders exactly, plain text with no links (an email carries these words, so a link here would be a
 * link we sent), and none of the never-on-screen words. Every message names only the catalogue's words, never the
 * edit's.
 */
@Component
@RequiredArgsConstructor
public class WordingTextRules {

    static final String FIELD = "text";

    private static final Pattern MARKUP = Pattern.compile("[<>]");
    // Any letters-dot-letters run or address, not a list of domain endings: a list is passed by the one it misses.
    private static final Pattern LINK_LIKE = Pattern.compile("(?i)(?:https?:|www\\.|mailto:|\\S\\.\\p{L}{2,}|\\w@\\w)");
    // A lone surrogate, U+FFFE and U+FFFF too: a Word report cannot hold them, and the file would not open.
    private static final Pattern INVISIBLE = Pattern.compile("[\\p{Cc}\\p{Cf}\\p{Cs}\\x{FFFE}\\x{FFFF}&&[^\\n]]");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private final WordingCatalogue catalogue;

    /** The edit as it will be stored: trimmed at its ends, and nothing else changed. */
    public String require(WordingEntry entry, String text) {
        String edited = text.strip();
        if (edited.isEmpty()) {
            throw refused("Write the text, or reset it to the shipped text.");
        }
        if (edited.length() > entry.maxLength()) {
            throw refused("Keep it to " + entry.maxLength() + " characters.");
        }
        if (MARKUP.matcher(edited).find()) {
            throw refused("Plain text only: take out the < and > characters.");
        }
        if (INVISIBLE.matcher(edited).find()) {
            throw refused("Take out the invisible characters: plain text only.");
        }
        if (addsALink(entry.shippedText(), edited)) {
            throw refused("Links and web addresses can't be added here. Take the address out.");
        }
        requirePlaceholders(entry, edited);
        // A word the shipped text already carries is the release's to change, not a reason to freeze the text.
        catalogue.neverOnScreenWordIn(edited)
                .filter(word -> !catalogue.neverOnScreenWordIn(entry.shippedText()).map(word::equals).orElse(false))
                .ifPresent(word -> {
            throw ApiException.withField(ErrorCode.WORDING_FORBIDDEN_WORD, FIELD,
                    "“" + word + "” can't appear on screen. Say it in the product's own"
                            + " words.");
        });
        return edited;
    }

    private void requirePlaceholders(WordingEntry entry, String edited) {
        Set<String> required = entry.placeholders();
        Set<String> present = WordingPlaceholders.of(edited);
        for (String name : required) {
            if (!present.contains(name)) {
                throw placeholders("Keep {" + name + "} exactly as written. It is filled in for each reader.");
            }
        }
        if (!required.containsAll(present)) {
            throw placeholders(required.isEmpty()
                    ? "This text fills nothing in. Take the word in braces out."
                    : "This text can only fill " + named(required) + ". Take the other word in braces out.");
        }
        // A text that ships with literal braces (a template's {{#tags}}) keeps the right to them.
        if (WordingPlaceholders.hasStrayBrace(edited) && !WordingPlaceholders.hasStrayBrace(entry.shippedText())) {
            throw placeholders("Braces are only for the words filled in for each reader. Take the other brace out.");
        }
    }

    /** An address the shipped text already carries may stay; any other is one we would be sending. */
    private static boolean addsALink(String shipped, String edited) {
        // Not Set.of: it refuses the repeated words every sentence has.
        Set<String> shippedWords = new HashSet<>(Arrays.asList(WHITESPACE.split(shipped)));
        return Arrays.stream(WHITESPACE.split(edited))
                .filter(word -> LINK_LIKE.matcher(word).find())
                .anyMatch(word -> !shippedWords.contains(word));
    }

    private static String named(Set<String> placeholders) {
        return placeholders.stream().map(name -> "{" + name + "}").collect(Collectors.joining(" and "));
    }

    private static ApiException refused(String message) {
        return ApiException.withField(ErrorCode.VALIDATION_FAILED, FIELD, message);
    }

    private static ApiException placeholders(String message) {
        return ApiException.withField(ErrorCode.WORDING_PLACEHOLDERS_CHANGED, FIELD, message);
    }
}
