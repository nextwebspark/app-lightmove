package app.lightmove.api.confidentialreport.service;

import java.util.List;
import java.util.Objects;

/** A model's answer and a review panel's edits may leave out any list or text. */
final class NullSafe {

    private NullSafe() {
    }

    static <T> List<T> withoutNulls(List<T> values) {
        return values == null ? List.of() : values.stream().filter(Objects::nonNull).toList();
    }

    static String orEmpty(String text) {
        return text == null ? "" : text.strip();
    }
}
