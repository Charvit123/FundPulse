import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { MIN_FUNDS } from '@/features/comparison/comparison-search';
import { apiGet } from '@/lib/api-client';
import { parseOverlap } from './overlap-data';

/** Asks for nothing with fewer than two codes. The earlier funds stay while others load. */
export function useOverlap(schemeCodes: readonly string[]) {
  const codes = schemeCodes.join();
  return useQuery({
    queryKey: ['overlap', codes],
    queryFn: ({ signal }) =>
      apiGet('/funds/overlap', { parse: parseOverlap, params: { schemeCodes: codes }, signal }),
    enabled: schemeCodes.length >= MIN_FUNDS,
    placeholderData: keepPreviousData,
  });
}
