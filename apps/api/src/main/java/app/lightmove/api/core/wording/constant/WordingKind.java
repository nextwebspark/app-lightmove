package app.lightmove.api.core.wording.constant;

import com.fasterxml.jackson.annotation.JsonValue;
import java.util.Arrays;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** What a text is on screen, which bounds how long an edit of it may run. Spelled as the catalogue spells it. */
@Getter
@RequiredArgsConstructor
public enum WordingKind {

    ERROR("error", 300),
    TOAST("toast", 200),
    EMPTY_STATE("empty-state", 300),
    DESCRIPTION("description", 600),
    HELP("help", 600),
    DIALOG("dialog", 600),
    BANNER("banner", 300),
    EMAIL("email", 1500),
    REPORT("report", 300);

    @JsonValue
    private final String value;
    private final int defaultMaxLength;

    public static WordingKind ofValue(String value) {
        return Arrays.stream(values())
                .filter(kind -> kind.value.equals(value))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No wording kind " + value));
    }
}
