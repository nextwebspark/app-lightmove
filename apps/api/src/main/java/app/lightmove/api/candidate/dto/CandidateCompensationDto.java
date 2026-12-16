package app.lightmove.api.candidate.dto;

import app.lightmove.api.common.location.validation.SuppliedCurrencyCode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * The Compensation section as the drawer edits it, nested so the currency stays with its figures: the current package,
 * then what a move would take ({@code expectations}), its figures in the same currency. No upper bound (weak currencies
 * quote large figures); only negatives are refused. The lists itemise {@code allowances} and {@code longTermIncentive}.
 * A client seat's read carries no {@code expectations}, and a save without them records none.
 */
public record CandidateCompensationDto(
        @SuppliedCurrencyCode
        String currency,

        @PositiveOrZero(message = "A base salary cannot be negative")
        Long baseSalary,

        @PositiveOrZero(message = "A bonus cannot be negative")
        Long bonus,

        @PositiveOrZero(message = "Allowances cannot be negative")
        Long allowances,

        @PositiveOrZero(message = "A long-term incentive cannot be negative")
        Long longTermIncentive,

        @Size(max = 100)
        String noticePeriod,

        @Valid
        @Size(max = 12, message = "A package lists 12 allowances at most")
        List<AllowanceLineDto> allowanceLines,

        @Size(max = 4)
        List<String> longTermIncentiveTypes,

        @Valid
        MoveExpectationsDto expectations
) {

    public boolean wouldRelabelExpectations(String newCurrency) {
        return expectations != null && expectations.toExpectations().wouldRelabel(currency, newCurrency);
    }
}
