package app.lightmove.api.candidate.constant;

import app.lightmove.api.common.constant.ApiValueEnum;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

/**
 * Why a client seat no longer sees someone whatever staff set (#1488, B12, D2): the firm restricted their processing,
 * they objected to being contacted (V280: hidden from every client), or their last answer on this position — to being
 * shared, or to being considered for it — was a no or a withdrawal. Kept by V246's and V280's triggers. Staff-only.
 */
@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
public enum ClientHiddenReason implements ApiValueEnum {

    PROCESSING_RESTRICTED("processing_restricted"),
    OBJECTED("objected"),
    SHARE_DECLINED("share_declined"),
    SHARE_WITHDRAWN("share_withdrawn");

    private final String value;
}
