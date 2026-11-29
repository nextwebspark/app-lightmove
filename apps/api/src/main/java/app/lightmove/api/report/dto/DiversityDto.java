package app.lightmove.api.report.dto;

import java.util.List;

/**
 * Chapter four, counted only from what the team recorded or confirmed (#1468) and only ever in aggregate: a country, or
 * a level's gender split, with fewer than {@code smallestGroup} people folds into {@code otherGroupLabel}, and a fold
 * still smaller is held back ({@code genderHeldBack}). Local-national status is what a localisation quota counts;
 * {@code nationalities} is citizenship. {@code levels} is every level somebody is mapped at.
 */
public record DiversityDto(List<String> levels, int smallestGroup, String otherGroupLabel,
                           LocalNationalSplitDto localNationals, List<LocalNationalLevelDto> localNationalByLevel,
                           List<NationalityRowDto> nationalities, int nationalityUnrecorded,
                           List<GenderLevelRowDto> genderByLevel, GenderSplitDto genderRecorded,
                           GenderSplitDto genderWithoutLevel, int genderUnrecorded, int genderHeldBack) {}
