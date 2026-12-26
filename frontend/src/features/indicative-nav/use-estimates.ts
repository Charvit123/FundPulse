import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { apiGet } from '@/lib/api-client';
import { parseContributions } from './contribution-data';
import { parseEstimateDay, parseEstimateDetail, parseEstimates } from './estimate-data';

/** New estimates arrive every few minutes. The browser asks only while the page is visible. */
const REFRESH_MS = 60_000;

const path = (schemeCode: string) =>
  `/funds/${encodeURIComponent(schemeCode)}/indicative-nav` as const;

export function useEstimate(schemeCode: string, { refreshes }: { refreshes: boolean }) {
  return useQuery({
    queryKey: ['indicative-nav', schemeCode, 'latest'],
    queryFn: ({ signal }) => apiGet(path(schemeCode), { parse: parseEstimateDetail, signal }),
    refetchInterval: refreshes && REFRESH_MS,
  });
}

/**
 * The estimates of one trading day.
 *
 * @param latest the time of the newest one, so that a new one is asked for
 */
export function useEstimateDay(schemeCode: string, tradeDate: string, latest: Date) {
  return useQuery({
    queryKey: ['indicative-nav', schemeCode, 'day', tradeDate, latest.toISOString()],
    queryFn: ({ signal }) =>
      apiGet(`${path(schemeCode)}/history`, {
        parse: parseEstimateDay,
        params: { date: tradeDate },
        signal,
      }),
    placeholderData: (previous, query) =>
      query?.queryKey[1] === schemeCode && query.queryKey[3] === tradeDate ? previous : undefined,
  });
}

/**
 * How much each share contributed to the latest estimate.
 *
 * @param latest the time of that estimate, so that a new one is asked for
 */
export function useContributions(schemeCode: string, latest: Date) {
  return useQuery({
    queryKey: ['indicative-nav', schemeCode, 'contributions', latest.toISOString()],
    queryFn: ({ signal }) =>
      apiGet(`${path(schemeCode)}/contributions`, { parse: parseContributions, signal }),
    placeholderData: (previous, query) =>
      query?.queryKey[1] === schemeCode ? previous : undefined,
  });
}

/** Asks for nothing without codes. */
export function useEstimates(
  schemeCodes: readonly string[],
  { refreshes }: { refreshes: boolean },
) {
  const codes = schemeCodes.join();
  return useQuery({
    queryKey: ['indicative-nav', 'several', codes],
    queryFn: ({ signal }) =>
      apiGet('/funds/indicative-nav', {
        parse: parseEstimates,
        params: { schemeCodes: codes },
        signal,
      }),
    enabled: codes !== '',
    placeholderData: keepPreviousData,
    refetchInterval: refreshes && REFRESH_MS,
  });
}
