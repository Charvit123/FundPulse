import { useQuery } from '@tanstack/react-query';
import { apiGet } from '@/lib/api-client';
import { parseLatestNav, parseNavHistory } from './nav-data';

const path = (schemeCode: string) => `/funds/${encodeURIComponent(schemeCode)}/nav` as const;

export function useLatestNav(schemeCode: string) {
  return useQuery({
    queryKey: ['official-nav', schemeCode, 'latest'],
    queryFn: ({ signal }) => apiGet(path(schemeCode), { parse: parseLatestNav, signal }),
  });
}

/** @param page counted from 1. The earlier page stays while the next one of the same plan loads. */
export function useNavHistory(schemeCode: string, page: number, size: number) {
  return useQuery({
    queryKey: ['official-nav', schemeCode, 'history', page, size],
    queryFn: ({ signal }) =>
      apiGet(`${path(schemeCode)}/history`, {
        parse: parseNavHistory,
        params: { page: page - 1, size },
        signal,
      }),
    placeholderData: (previous, query) =>
      query?.queryKey[1] === schemeCode ? previous : undefined,
  });
}
