package app.lightmove.api.candidate.model;

import java.util.UUID;
import org.springframework.modulith.NamedInterface;

/**
 * What the record holds now for every field a recorded call may change, so a suggestion is shown against it and one
 * equal to it is never offered. {@code relocationTagId} is the workspace's live "Open to relocate" tag, or null;
 * {@code expectations} are what a move would take, held in {@code currency}.
 */
@NamedInterface(name = "api", propagate = false)
public record CallHeldFields(String noticePeriod, String currency, Long baseSalary, Long bonus, Long allowances,
                             Long longTermIncentive, String city, String country, String motivation,
                             UUID relocationTagId, boolean openToRelocate, MoveExpectations expectations) {

    public CandidateCompensation compensation() {
        return new CandidateCompensation(currency, baseSalary, bonus, allowances, longTermIncentive, noticePeriod, null);
    }

    public boolean wouldRelabel(String newCurrency, boolean replacesBase, boolean replacesBonus,
                                boolean replacesAllowances) {
        return compensation().wouldRelabel(newCurrency, replacesBase, replacesBonus, replacesAllowances, expectations);
    }
}
