package com.fundpulse.shared.api;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;

public final class Median {

    private static final BigDecimal TWO = BigDecimal.valueOf(2);

    private Median() {
    }

    /** The middle value, or the exact mean of the two middle ones. Null without values. */
    public static BigDecimal of(Collection<BigDecimal> values) {
        if (values.isEmpty()) {
            return null;
        }
        List<BigDecimal> sorted = values.stream().sorted().toList();
        int middle = sorted.size() / 2;
        // Dividing by two never leaves a repeating decimal, so this is exact.
        return sorted.size() % 2 == 1 ? sorted.get(middle) : sorted.get(middle - 1).add(sorted.get(middle)).divide(TWO);
    }
}
