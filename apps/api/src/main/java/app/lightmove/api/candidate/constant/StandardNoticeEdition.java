package app.lightmove.api.candidate.constant;

import java.time.LocalDate;

/**
 * The edition of Uncava's standard privacy notice in force, recorded against everyone told under it. The words are the
 * SPA's ({@code hostedNoticeCopy.ts}); a change to them is a new edition here, in the same change.
 */
public final class StandardNoticeEdition {

    public static final String CURRENT = "uncava-2026-12-13";
    public static final LocalDate PUBLISHED_ON = LocalDate.of(2026, 12, 13);

    private StandardNoticeEdition() {
    }
}
