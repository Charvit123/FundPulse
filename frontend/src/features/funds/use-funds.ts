import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { apiGet } from '@/lib/api-client';
import { toApiParams, type ExplorerSearch } from './explorer-search';
import { parseChoices, parseFundDetail, parseFundList } from './fund-data';

/** Fund lists change at most a few times a day. */
const CHOICES_STALE_MS = 10 * 60_000;

/** Keeps the earlier list on screen while the next one loads. */
export function useFunds(search: ExplorerSearch) {
  const params = toApiParams(search);
  return useQuery({
    queryKey: ['funds', 'list', params],
    queryFn: ({ signal }) => apiGet('/funds', { parse: parseFundList, params, signal }),
    placeholderData: keepPreviousData,
  });
}

/** The fund that a scheme code belongs to. */
export function useFund(schemeCode: string, { enabled = true } = {}) {
  return useQuery({
    queryKey: ['funds', 'detail', schemeCode],
    queryFn: ({ signal }) =>
      apiGet(`/funds/${encodeURIComponent(schemeCode)}`, { parse: parseFundDetail, signal }),
    enabled,
  });
}

function useChoices(path: '/amcs' | '/fund-categories') {
  return useQuery({
    queryKey: ['funds', 'choices', path],
    queryFn: ({ signal }) => apiGet(path, { parse: parseChoices, signal }),
    staleTime: CHOICES_STALE_MS,
  });
}

export const useAmcs = () => useChoices('/amcs');
export const useCategories = () => useChoices('/fund-categories');
