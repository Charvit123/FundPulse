import { useQuery } from '@tanstack/react-query';
import { apiGet } from '@/lib/api-client';
import { parseMarketStatus } from './market-status';

const REFRESH_MS = 60_000;

/** Refreshes every minute, and only while the tab is visible. */
export function useMarketStatus() {
  return useQuery({
    queryKey: ['market-data', 'status'],
    queryFn: ({ signal }) => apiGet('/market-data/status', { parse: parseMarketStatus, signal }),
    refetchInterval: REFRESH_MS,
  });
}
