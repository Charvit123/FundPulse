package com.fundpulse.fund.api;

/**
 * What a visible scheme code stands for.
 *
 * @param schemeId     the fund that the plan belongs to. All its plans share one portfolio
 * @param plan         null when the source does not say
 * @param option       null when the source does not say, or says something unknown
 * @param categoryCode null when the fund has no known category
 */
public record PlanProfile(
        long id, long schemeId, long amcId, String schemeCode, PlanType plan, OptionType option, String categoryCode) {
}
