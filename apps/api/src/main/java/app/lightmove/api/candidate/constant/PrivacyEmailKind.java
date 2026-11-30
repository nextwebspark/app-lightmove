package app.lightmove.api.candidate.constant;

import app.lightmove.api.common.constant.ApiValueEnum;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

/** A privacy email whose words the firm may make its own (#1477). */
@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
public enum PrivacyEmailKind implements ApiValueEnum {

    CONSENT_RENEWAL("consent_renewal");

    private final String value;
}
