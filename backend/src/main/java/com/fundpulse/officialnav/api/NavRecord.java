package com.fundpulse.officialnav.api;

import java.time.LocalDate;
import java.util.Set;

/**
 * One NAV as a source states it, before any check of its content.
 *
 * @param isins      ISINs that the source gives for the scheme code
 * @param value      the NAV exactly as published. It may be something else, such as "N.A."
 * @param sourceLine the whole row, kept when it is rejected
 */
public record NavRecord(String schemeCode, Set<String> isins, String value, LocalDate navDate, String sourceLine) {
}
