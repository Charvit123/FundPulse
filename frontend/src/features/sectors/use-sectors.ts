import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { MIN_FUNDS } from '@/features/comparison/comparison-search';
import { apiGet } from '@/lib/api-client';
import { parseFundSectors, parseSectorComparison } from './sector-data';

export function useFundSectors(schemeCode: string) {
  return useQuery({
    queryKey: ['sectors', schemeCode],
    queryFn: ({ signal }) =>
      apiGet(`/funds/${encodeURIComponent(schemeCode)}/sectors`, {
        parse: parseFundSectors,
        signal,
      }),
  });
}

/** Asks for nothing with fewer than two codes. The earlier funds stay while others load. */
export function useSectorComparison(schemeCodes: readonly string[]) {
  const codes = schemeCodes.join();
  return useQuery({
    queryKey: ['sectors', 'compared', codes],
    queryFn: ({ signal }) =>
      apiGet('/funds/sectors', {
        parse: parseSectorComparison,
        params: { schemeCodes: codes },
        signal,
      }),
    enabled: schemeCodes.length >= MIN_FUNDS,
    placeholderData: keepPreviousData,
  });
}
