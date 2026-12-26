import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { apiGet } from '@/lib/api-client';
import { parseFundAccuracies, parseOverview, parsePlanAccuracy } from './accuracy-data';
import type { AccuracySearch } from './use-accuracy-search';

const toParams = ({ period, basis, method }: AccuracySearch) => ({
  period,
  basis,
  ...(method && { method }),
});

const withCategory = (search: AccuracySearch) => ({
  ...toParams(search),
  ...(search.category && { category: search.category }),
});

/** Over all funds that estimates are approved for. */
export function useAccuracyOverview(search: AccuracySearch) {
  const params = withCategory(search);
  return useQuery({
    queryKey: ['accuracy', 'overview', params],
    queryFn: ({ signal }) =>
      apiGet('/estimation-accuracy', { parse: parseOverview, params, signal }),
    placeholderData: keepPreviousData,
  });
}

export function useFundAccuracies(search: AccuracySearch) {
  const params = { ...withCategory(search), page: search.page - 1, size: search.size };
  return useQuery({
    queryKey: ['accuracy', 'funds', params],
    queryFn: ({ signal }) =>
      apiGet('/estimation-accuracy/funds', { parse: parseFundAccuracies, params, signal }),
    placeholderData: keepPreviousData,
  });
}

export function usePlanAccuracy(schemeCode: string, search: AccuracySearch) {
  const params = toParams(search);
  return useQuery({
    queryKey: ['accuracy', 'plan', schemeCode, params],
    queryFn: ({ signal }) =>
      apiGet(`/funds/${encodeURIComponent(schemeCode)}/estimation-accuracy`, {
        parse: parsePlanAccuracy,
        params,
        signal,
      }),
    placeholderData: (previous, query) =>
      query?.queryKey[2] === schemeCode ? previous : undefined,
  });
}
