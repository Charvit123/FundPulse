import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { apiGet } from '@/lib/api-client';
import {
  parseComparedPerformance,
  parseDailyNavs,
  parseNavSeries,
  parsePerformance,
  parseRollingReturns,
  type RollingWindow,
} from './performance-data';

const path = (schemeCode: string) => `/funds/${encodeURIComponent(schemeCode)}` as const;

export function usePerformance(schemeCode: string) {
  return useQuery({
    queryKey: ['performance', schemeCode, 'periods'],
    queryFn: ({ signal }) =>
      apiGet(`${path(schemeCode)}/performance`, { parse: parsePerformance, signal }),
  });
}

/** Every NAV of the plan. The chart cuts out the chosen period, so changing it needs no request. */
export function useNavSeries(schemeCode: string) {
  return useQuery({
    queryKey: ['official-nav', schemeCode, 'series'],
    queryFn: ({ signal }) =>
      apiGet(`${path(schemeCode)}/nav/series`, { parse: parseNavSeries, signal }),
  });
}

export function useRollingReturns(schemeCode: string, window: RollingWindow) {
  return useQuery({
    queryKey: ['performance', schemeCode, 'rolling', window],
    queryFn: ({ signal }) =>
      apiGet(`${path(schemeCode)}/performance/rolling`, {
        parse: parseRollingReturns,
        params: { window },
        signal,
      }),
  });
}

/** @param page counted from 1. The earlier page stays while the next one of the same period loads. */
export function useDailyNavs(
  schemeCode: string,
  from: string | undefined,
  page: number,
  size: number,
) {
  return useQuery({
    queryKey: ['performance', schemeCode, 'daily', from, page, size],
    queryFn: ({ signal }) =>
      apiGet(`${path(schemeCode)}/performance/daily`, {
        parse: parseDailyNavs,
        params: { from, page: page - 1, size },
        signal,
      }),
    placeholderData: (previous, query) =>
      query?.queryKey[1] === schemeCode && query.queryKey[3] === from ? previous : undefined,
  });
}

/** Asks for nothing without codes. */
export function useComparedPerformance(schemeCodes: readonly string[]) {
  const codes = schemeCodes.join();
  return useQuery({
    queryKey: ['performance', 'compared', codes],
    queryFn: ({ signal }) =>
      apiGet('/funds/performance', {
        parse: parseComparedPerformance,
        params: { schemeCodes: codes },
        signal,
      }),
    enabled: codes !== '',
    placeholderData: keepPreviousData,
  });
}
