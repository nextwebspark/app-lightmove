package app.lightmove.api.migration.model;

import java.util.List;

/** One of the firm's live pipeline statuses, under its stage, with the exit reasons it offers. */
public record FirmStatus(String key, String label, String stageKey, String stageLabel, boolean outOfProcess,
                         List<FirmReason> reasons) {

    public boolean offersReasons() {
        return !reasons.isEmpty();
    }

    public boolean offers(String reasonKey) {
        return reasons.stream().anyMatch(reason -> reason.key().equals(reasonKey));
    }
}
