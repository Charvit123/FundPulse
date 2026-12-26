package com.fundpulse.fund.domain;

import com.fundpulse.fund.api.OptionType;
import com.fundpulse.fund.api.PlanType;
import java.util.List;

/**
 * What a visitor is looking for. Empty lists and nulls do not limit the result.
 *
 * @param text words that must all be in the fund or AMC name, or exactly one scheme code or ISIN
 */
public record FundSearch(
        String text,
        List<String> amcs,
        List<String> categories,
        PlanType plan,
        OptionType option,
        SchemeStatus status,
        Sort sort,
        Direction direction,
        int page,
        int size) {

    public enum Sort {
        NAME, AMC, CATEGORY
    }

    public enum Direction {
        ASC, DESC
    }
}
