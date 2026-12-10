package app.lightmove.api.candidate.constant;

import app.lightmove.api.common.constant.ApiValueEnum;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

/** How a privacy request reached the firm: the person's own privacy page, or an admin logging one sent another way. */
@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
public enum PrivacyRequestSource implements ApiValueEnum {

    PRIVACY_PAGE("privacy_page"),
    LOGGED("logged");

    private final String value;
}
