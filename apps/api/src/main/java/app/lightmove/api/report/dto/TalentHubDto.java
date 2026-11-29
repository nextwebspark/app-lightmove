package app.lightmove.api.report.dto;

import java.util.List;

/**
 * One country the mapped talent sits in — a country, not a city, as most rows carry no city. Its shares count only
 * executives whose level chapter four shows alone, and each is null where {@code SmallGroups}' rule holds it back.
 * {@code medianPackage} is in the brief's currency, null when none disclosed.
 */
public record TalentHubDto(String country, int count, List<LevelCountDto> depth,
                           List<String> employers, int interested, Integer gccNationals,
                           Integer localNationalConfirmed, Integer female, Integer recordedGender, Long medianPackage,
                           MapPointDto point) {}
