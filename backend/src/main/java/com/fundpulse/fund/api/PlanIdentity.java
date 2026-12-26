package com.fundpulse.fund.api;

import java.util.Set;

/** @param isins the plan's known ISINs, from none to two */
public record PlanIdentity(long id, Set<String> isins) {
}
