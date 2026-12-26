package com.fundpulse.officialnav.domain;

import java.math.BigDecimal;
import java.time.LocalDate;

/** @param sourceText the value exactly as published */
public record ValidNav(long planId, LocalDate navDate, BigDecimal nav, String sourceText) {
}
