import type { DataStatus } from '@/components/Badge';
import { formatIstMoment } from '@/lib/format';

const FEED_STATUSES = ['CURRENT', 'DELAYED', 'STALE', 'UNAVAILABLE'] as const;

/** The part of `GET /api/v1/market-data/status` that the header needs. */
export interface MarketStatus {
  /** True when prices are invented. The page must then say so. */
  demo: boolean;
  status: (typeof FEED_STATUSES)[number];
  marketOpen: boolean;
  delayMinutes: number | null;
  /** UTC instant of the newest price. */
  pricesAsOf: string | null;
}

export function parseMarketStatus(body: unknown): MarketStatus {
  if (typeof body !== 'object' || body === null) throw new Error('Expected an object');
  const { demo, status, marketOpen, delayMinutes, pricesAsOf } = body as Record<string, unknown>;
  const knownStatus = FEED_STATUSES.find((known) => known === status);
  if (
    typeof demo !== 'boolean' ||
    typeof marketOpen !== 'boolean' ||
    !knownStatus ||
    !(delayMinutes === null || typeof delayMinutes === 'number') ||
    !(
      pricesAsOf === null ||
      (typeof pricesAsOf === 'string' && !Number.isNaN(Date.parse(pricesAsOf)))
    )
  ) {
    throw new Error('Market status is missing a required field');
  }
  return { demo, status: knownStatus, marketOpen, delayMinutes, pricesAsOf };
}

export interface MarketStatusText {
  text: string;
  /** Set only when the reader should take notice. A normal delay is stated in the text. */
  badge?: DataStatus;
}

/** @param refreshFailed the last update failed, so `market` is an older answer */
export function describeMarketStatus(
  market: MarketStatus,
  now: Date,
  refreshFailed = false,
): MarketStatusText {
  const badge = market.status === 'STALE' || refreshFailed ? 'STALE' : undefined;
  // An older answer cannot say whether the market is still open.
  const session = refreshFailed ? '' : market.marketOpen ? 'Market open. ' : 'Market closed. ';
  if (market.status === 'UNAVAILABLE' || !market.pricesAsOf) {
    return { text: `${session}Stock prices are not available`, badge };
  }
  const time = formatIstMoment(new Date(market.pricesAsOf), now);
  const delay = market.delayMinutes ? `, delayed by at least ${market.delayMinutes} min` : '';
  return { text: `${session}Prices to ${time}${delay}`, badge };
}
