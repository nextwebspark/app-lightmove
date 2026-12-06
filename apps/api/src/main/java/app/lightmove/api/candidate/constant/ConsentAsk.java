package app.lightmove.api.candidate.constant;

import app.lightmove.api.common.constant.ApiValueEnum;
import java.util.List;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

/**
 * What a consent request email asks (V280) and the answers it offers, broadest first and none pre-selected: about a
 * position, about future roles alone, or whether to renew a yes to future roles before it ends.
 */
@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
public enum ConsentAsk implements ApiValueEnum {

    POSITION("position", List.of(ConsentChoice.ALL_ROLES, ConsentChoice.THIS_ROLE, ConsentChoice.DECLINED)),
    FUTURE_ROLES("future_roles", List.of(ConsentChoice.ALL_ROLES, ConsentChoice.DECLINED)),
    /** {@code none} lets the consent end on its date: it records nothing, and only closes the renewal. */
    RENEWAL("renewal", List.of(ConsentChoice.ALL_ROLES, ConsentChoice.NONE));

    private final String value;
    private final List<ConsentChoice> choices;

    public boolean offers(ConsentChoice choice) {
        return choices.contains(choice);
    }
}
