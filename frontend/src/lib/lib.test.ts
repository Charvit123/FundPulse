import { describe, expect, it } from 'vitest';
import { ApiError } from './api-client';
import { describeError } from './describe-error';
import { readConfig } from './env';
import { formatCoverage, formatIstDate, formatIstMoment, formatIstTime } from './format';
import { retryDelay, shouldRetry } from './query-client';
import { sortRows } from './sort-rows';

describe('readConfig', () => {
  it('uses the same-origin API by default and removes trailing slashes', () => {
    expect(readConfig({}).apiBaseUrl).toBe('/api/v1');
    expect(readConfig({ VITE_API_BASE_URL: 'https://api.example/v1//' }).apiBaseUrl).toBe(
      'https://api.example/v1',
    );
  });

  it.each(['api/v1', '//other.example', 'ftp://example'])('rejects %s', (value) => {
    expect(() => readConfig({ VITE_API_BASE_URL: value })).toThrow('VITE_API_BASE_URL');
  });
});

describe('date and time formats', () => {
  it('shows UTC instants in India time', () => {
    // 19:00 UTC is 00:30 the next day in India.
    const instant = new Date('2026-09-23T19:00:00Z');
    expect(formatIstTime(instant)).toBe('00:30 IST');
    expect(formatIstDate(instant)).toBe('24 Sep 2026');
  });

  it('adds the date only when it is not today in India', () => {
    const instant = new Date('2026-12-24T08:50:00Z');
    expect(formatIstMoment(instant, new Date('2026-12-24T18:29:00Z'))).toBe('14:20 IST');
    expect(formatIstMoment(instant, new Date('2026-12-24T18:31:00Z'))).toBe(
      '24 Dec 2026, 14:20 IST',
    );
  });
});

describe('sortRows', () => {
  const rows = [{ v: 2 }, { v: null }, { v: 10 }, { v: -1 }];

  it('keeps missing values last in both directions', () => {
    const sorted = (direction: 'ascending' | 'descending') =>
      sortRows(rows, (row) => row.v, direction).map((row) => row.v);
    expect(sorted('ascending')).toEqual([-1, 2, 10, null]);
    expect(sorted('descending')).toEqual([10, 2, -1, null]);
  });

  it('does not change the original list', () => {
    sortRows(rows, (row) => row.v, 'ascending');
    expect(rows[0]).toEqual({ v: 2 });
  });
});

describe('retry rules', () => {
  const http = (status: number, retryAfterSeconds?: number) =>
    new ApiError('http', 'test', { status, retryAfterSeconds });

  it('retries server and network failures twice', () => {
    expect(shouldRetry(1, http(503))).toBe(true);
    expect(shouldRetry(2, http(503))).toBe(false);
    expect(shouldRetry(0, new ApiError('network', 'test'))).toBe(true);
  });

  it('never retries a request that would fail again', () => {
    expect(shouldRetry(0, http(400))).toBe(false);
    expect(shouldRetry(0, http(404))).toBe(false);
    expect(shouldRetry(0, new ApiError('invalid-response', 'test'))).toBe(false);
  });

  it('waits as long as the server asks, once', () => {
    expect(shouldRetry(0, http(429, 7))).toBe(true);
    expect(shouldRetry(1, http(429, 7))).toBe(false);
    expect(shouldRetry(0, http(429, 3600))).toBe(false);
    expect(retryDelay(0, http(429, 7))).toBe(7000);
  });
});

describe('describeError', () => {
  it('explains a failure without technical terms', () => {
    expect(describeError(new ApiError('network', 'x')).title).toBe(
      'FundPulse could not be reached',
    );
    expect(
      describeError(new ApiError('http', 'x', { status: 429, retryAfterSeconds: 20 })).description,
    ).toBe('Try again in 20 seconds.');
    expect(describeError(new Error('secret stack detail'))).toEqual({
      title: 'This section could not be loaded',
      description: 'The rest of the page still works. Try again in a moment.',
    });
  });
});

it('rounds coverage down, so that it does not seem to reach a limit', () => {
  expect(formatCoverage('84.9999')).toBe('84.99%');
  expect(formatCoverage('100.0000')).toBe('100.00%');
});
