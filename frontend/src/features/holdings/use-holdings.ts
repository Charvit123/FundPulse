import { useQuery } from '@tanstack/react-query';
import { apiGet } from '@/lib/api-client';
import { parseChanges } from './changes-data';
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

/** Without days, the API compares the latest portfolio with the one before it. */
export function usePortfolioChanges(
  schemeCode: string,
  from: string | undefined,
  to: string | undefined,
) {
  return useQuery({
    queryKey: ['holdings', schemeCode, 'changes', from, to],
    queryFn: ({ signal }) =>
      apiGet(`${path(schemeCode)}/changes`, { parse: parseChanges, params: { from, to }, signal }),
    // Another pair of days of the same fund. The portfolio of another fund is never shown meanwhile.
    placeholderData: (previous, query) =>
      query?.queryKey[1] === schemeCode ? previous : undefined,
  });
}
