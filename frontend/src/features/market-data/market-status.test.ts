import { describe, expect, it } from 'vitest';
import { demoStatus } from '@/test/render-app';
import { describeMarketStatus, parseMarketStatus } from './market-status';

const market = parseMarketStatus(demoStatus);
const now = new Date('2026-12-24T09:06:00Z');

describe('parseMarketStatus', () => {
  it('accepts null where the API allows it', () => {
    expect(
      parseMarketStatus({
        ...demoStatus,
        status: 'UNAVAILABLE',
        delayMinutes: null,
        pricesAsOf: null,
      }),
    ).toMatchObject({ pricesAsOf: null });
  });

  it.each([
    undefined,
    { ...demoStatus, demo: undefined },
    { ...demoStatus, status: 'LIVE' },
    { ...demoStatus, pricesAsOf: 'soon' },
  ])('rejects a wrong body', (body) => {
    expect(() => parseMarketStatus(body)).toThrow();
  });
});

describe('describeMarketStatus', () => {
  it('states the session, the price time and the delay', () => {
    expect(describeMarketStatus(market, now)).toEqual({
      text: 'Market open. Prices to 14:20 IST, delayed by at least 15 min',
      badge: undefined,
    });
  });

  it('marks stale prices', () => {
    expect(describeMarketStatus({ ...market, status: 'STALE' }, now).badge).toBe('STALE');
  });

  it('does not claim the market is open when the last update failed', () => {
    const result = describeMarketStatus(market, now, true);
    expect(result.text).toBe('Prices to 14:20 IST, delayed by at least 15 min');
    expect(result.badge).toBe('STALE');
  });

  it('says so when there are no prices', () => {
    expect(
      describeMarketStatus({ ...market, status: 'UNAVAILABLE', marketOpen: false }, now).text,
    ).toBe('Market closed. Stock prices are not available');
  });
});
