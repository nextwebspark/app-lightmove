package app.lightmove.api.confidentialreport.constant;

import app.lightmove.api.common.constant.ApiValueEnum;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

/** How an uploaded template draws a competency's level. */
@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
public enum RatingStyle implements ApiValueEnum {

    /** A bar whose length is the level. */
    BAR("bar"),
    /** A mark in the column of the level, under a header row naming the levels. */
    COLUMN_MARK("columnMark"),
    /** The level's name written out. */
    WORD("word"),
    /** A run of symbols, as many filled as the level. */
    SYMBOLS("symbols");

    private final String value;
}
