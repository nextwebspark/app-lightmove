package app.lightmove.api.strategy.dto;

import java.util.List;

/**
 * Everything the Strategy screen needs before it draws. The universe's facet counts are the same for
 * every mandate, so they are a separate read. {@code assistantOffered} is false while the assistant is
 * switched off, so AI Research is hidden rather than refused on press.
 */
public record StrategyResponse(StrategyFilterDto filter, PeopleFilterDto peopleFilter,
                               List<CompanyRefDto> offLimits, List<SavedSearchResponse> searches,
                               boolean assistantOffered) {}
