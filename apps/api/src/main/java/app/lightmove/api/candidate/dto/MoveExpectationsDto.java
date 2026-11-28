package app.lightmove.api.candidate.dto;

import app.lightmove.api.candidate.constant.Mobility;
import app.lightmove.api.candidate.model.MoveExpectations;
import app.lightmove.api.common.constant.ApiValueEnum;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/** What a move would take, as the Compensation section edits it; {@code mobility} is a {@link Mobility} token. */
public record MoveExpectationsDto(
        @PositiveOrZero(message = "An expected base cannot be negative")
        Long expectedBaseSalary,

        @PositiveOrZero(message = "An expected package cannot be negative")
        Long expectedTotalPackage,

        @Size(max = MoveExpectations.LONGEST_NOTE, message = "Keep it to {max} characters")
        String expectedPackageNote,

        @Size(max = 16)
        String mobility,

        @Size(max = MoveExpectations.LONGEST_NOTE, message = "Keep it to {max} characters")
        String mobilityNote,

        @Size(max = MoveExpectations.LONGEST_AVAILABLE_FROM, message = "Keep it to {max} characters")
        String availableFrom
) {

    public static MoveExpectationsDto of(MoveExpectations expectations) {
        return new MoveExpectationsDto(expectations.expectedBaseSalary(), expectations.expectedTotalPackage(),
                expectations.expectedPackageNote(),
                expectations.mobility() == null ? null : expectations.mobility().value(),
                expectations.mobilityNote(), expectations.availableFrom());
    }

    public MoveExpectations toExpectations() {
        return new MoveExpectations(expectedBaseSalary, expectedTotalPackage, expectedPackageNote,
                ApiValueEnum.parse(Mobility.class, mobility, null, "mobility"), mobilityNote, availableFrom);
    }
}
