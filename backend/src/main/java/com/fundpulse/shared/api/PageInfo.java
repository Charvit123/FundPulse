package com.fundpulse.shared.api;

/** Position of a page in a list. The first page is 0. */
public record PageInfo(int number, int size, long totalElements) {
}
