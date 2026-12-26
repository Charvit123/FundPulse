package com.fundpulse.fund.api;

/**
 * What a visible scheme code stands for.
 *
 * @param plan         null when the source does not say
 * @param option       null when the source does not say, or says something unknown
 * @param categoryCode null when the fund has no known category
 */
public record PlanProfile(long id, String schemeCode, PlanType plan, OptionType option, String categoryCode) {
}
