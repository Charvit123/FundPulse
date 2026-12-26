import { useQuery } from '@tanstack/react-query';
import { apiGet } from '@/lib/api-client';
import { parseDisclosureHistory, parsePortfolio } from './holdings-data';

/** The most the API gives at once. It is more than eight years of monthly portfolios. */
const HISTORY_SIZE = 100;

const path = (schemeCode: string) => `/funds/${encodeURIComponent(schemeCode)}/holdings` as const;

/** @param asOf the day of an earlier portfolio, or undefined for the latest */
export function usePortfolio(schemeCode: string, asOf: string | undefined) {
  return useQuery({
    queryKey: ['holdings', schemeCode, 'portfolio', asOf],
    queryFn: ({ signal }) =>
      apiGet(path(schemeCode), { parse: parsePortfolio, params: { asOf }, signal }),
  });
}

export function useDisclosureHistory(schemeCode: string) {
  return useQuery({
    queryKey: ['holdings', schemeCode, 'history'],
    queryFn: ({ signal }) =>
      apiGet(`${path(schemeCode)}/history`, {
        parse: parseDisclosureHistory,
        params: { size: HISTORY_SIZE },
        signal,
      }),
  });
}
