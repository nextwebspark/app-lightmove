package app.lightmove.api.candidate.constant;

import app.lightmove.api.common.constant.ApiValueEnum;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

/**
 * Whether an executive counts towards a Gulf localisation quota (Emiratisation, Nitaqat), as the team recorded it and
 * never guessed (#1468, V264). Null is "not confirmed", which no report counts on either side.
 */
@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
public enum LocalNational implements ApiValueEnum {

    UAE_NATIONAL("uae_national", "UAE national", true),

    KSA_NATIONAL("ksa_national", "KSA national", true),

    OTHER_GCC_NATIONAL("other_gcc_national", "Other GCC national", true),

    NOT_LOCAL_NATIONAL("not_local_national", "Not a local national", false);

    private final String value;
    private final String label;
    private final boolean gcc;

    public static LocalNational fromValue(String value) {
        return ApiValueEnum.fromValue(LocalNational.class, value);
    }
}
