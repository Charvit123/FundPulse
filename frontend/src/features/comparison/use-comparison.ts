import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { apiGet } from '@/lib/api-client';
import { parseComparison, parseGrowth } from './comparison-data';
import { MIN_FUNDS, type GrowthPeriod } from './comparison-search';

/** Asks for nothing with fewer than two codes. The earlier funds stay while others load. */
export function useComparison(schemeCodes: readonly string[]) {
  const codes = schemeCodes.join();
  return useQuery({
    queryKey: ['comparison', 'funds', codes],
    queryFn: ({ signal }) =>
      apiGet('/funds/compare', {
        parse: parseComparison,
        params: { schemeCodes: codes },
        signal,
      }),
    enabled: schemeCodes.length >= MIN_FUNDS,
    placeholderData: keepPreviousData,
  });
}

export function useGrowth(schemeCodes: readonly string[], period: GrowthPeriod) {
  const codes = schemeCodes.join();
  return useQuery({
    queryKey: ['comparison', 'growth', codes, period],
    queryFn: ({ signal }) =>
      apiGet('/funds/compare/growth', {
        parse: parseGrowth,
        params: { schemeCodes: codes, period },
        signal,
      }),
    placeholderData: keepPreviousData,
  });
}
