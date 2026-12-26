package com.fundpulse.marketoverview.domain;

import com.fundpulse.inav.api.MarketEstimates.FundMovement;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * How many funds are estimated to be up and down, as section 11 of EQ-1 in docs/FINANCIAL_CALCULATIONS.md defines it.
 *
 * @param unchanged funds whose movement is 0.00% with the two decimals that pages show
 * @param direction null without any fund
 */
public record Breadth(int up, int down, int unchanged, Direction direction) {

    /** Below this share, the direction is called mixed. */
    private static final BigDecimal MOST = new BigDecimal("0.60");

    public enum Direction {
        MOSTLY_UP, MOSTLY_DOWN, MOSTLY_UNCHANGED, MIXED
    }

    static Breadth of(List<FundMovement> funds) {
        int up = (int) funds.stream().filter(fund -> sign(fund.movement()) > 0).count();
        int down = (int) funds.stream().filter(fund -> sign(fund.movement()) < 0).count();
        int unchanged = funds.size() - up - down;
        return new Breadth(up, down, unchanged, funds.isEmpty() ? null
                : isMost(up, funds.size()) ? Direction.MOSTLY_UP
                : isMost(down, funds.size()) ? Direction.MOSTLY_DOWN
                : isMost(unchanged, funds.size()) ? Direction.MOSTLY_UNCHANGED : Direction.MIXED);
    }

    /** The sign of a movement as it is shown, in percent with two decimals. */
    static int sign(BigDecimal movement) {
        return movement.setScale(4, RoundingMode.HALF_EVEN).signum();
    }

    private static boolean isMost(int part, int all) {
        return BigDecimal.valueOf(part).compareTo(MOST.multiply(BigDecimal.valueOf(all))) >= 0;
    }
}
