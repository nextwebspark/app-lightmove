package app.lightmove.api.candidate.constant;

import app.lightmove.api.common.constant.ApiValueEnum;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

/** Where the firm is regulated (#1479). Which of these require consent mode is the deployment's to say. */
@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
public enum PrivacyJurisdiction implements ApiValueEnum {

    UAE("uae"),
    UAE_DIFC("uae_difc"),
    UAE_ADGM("uae_adgm"),
    EU("eu"),
    UK("uk"),
    KSA("ksa"),
    QATAR("qatar"),
    OTHER("other");

    private final String value;
}
