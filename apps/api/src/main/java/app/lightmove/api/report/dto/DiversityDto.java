package app.lightmove.api.report.dto;

import java.util.List;

/**
 * Chapter four, from recorded values only (#1468) and under {@code SmallGroups}' rule: every total counts shown groups
 * alone, and a held-back group is a bare headcount. {@code genderWithoutLevel} is null while it is held back.
 */
public record DiversityDto(List<String> levels, int smallestGroup, String otherGroupLabel,
                           LocalNationalSplitDto localNationals, List<LocalNationalLevelDto> localNationalByLevel,
                           int localNationalHeldBack, List<NationalityRowDto> nationalities,
                           int nationalityUnrecorded, int nationalityHeldBack, List<GenderLevelRowDto> genderByLevel,
                           GenderSplitDto genderRecorded, GenderSplitDto genderWithoutLevel, int genderUnrecorded,
                           int genderHeldBack) {}
