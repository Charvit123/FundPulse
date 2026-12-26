import { useQuery } from '@tanstack/react-query';
import { apiGet } from '@/lib/api-client';
import { parseCategoryMovers, parseOverview } from './overview-data';

/** New estimates arrive every few minutes. The browser asks only while the page is visible. */
const REFRESH_MS = 60_000;

/** One request for the whole dashboard. The Market Overview page shares the answer. */
export function useMarketOverview({ refreshes }: { refreshes: boolean }) {
  return useQuery({
    queryKey: ['market', 'overview'],
    queryFn: ({ signal }) => apiGet('/market/overview', { parse: parseOverview, signal }),
    refetchInterval: refreshes && REFRESH_MS,
  });
}

/**
 * The movers of one category. Asks for nothing without one, because the overview has the movers of all categories.
 *
 * @param latest the time of the newest estimates, so that new ones are asked for
 */
export function useCategoryMovers(category: string, latest: Date) {
  return useQuery({
    queryKey: ['market', 'movers', category, latest.toISOString()],
    queryFn: ({ signal }) =>
      apiGet('/market/movers', { parse: parseCategoryMovers, params: { category }, signal }),
    enabled: category !== '',
    placeholderData: (previous, query) => (query?.queryKey[2] === category ? previous : undefined),
  });
}
