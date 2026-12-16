package app.lightmove.api.confidentialreport.service;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.util.StringUtils;

/** A model's answer, the record and a review panel's edits may leave out any list or text. */
final class NullSafe {

    private NullSafe() {
    }

    static <T> List<T> withoutNulls(List<T> values) {
        return values == null ? List.of() : values.stream().filter(Objects::nonNull).toList();
    }

    static String orEmpty(String text) {
        return text == null ? "" : text.strip();
    }

    /** The present parts, stripped and joined; null where none is. */
    static String joined(String separator, String... parts) {
        String text = Stream.of(parts).filter(StringUtils::hasText).map(String::strip)
                .collect(Collectors.joining(separator));
        return text.isEmpty() ? null : text;
    }
}
