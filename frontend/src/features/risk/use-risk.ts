import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { apiGet } from '@/lib/api-client';
import { parseComparedRisk, parseFalls, parseFundRisk, type RiskPeriod } from './risk-data';

const path = (schemeCode: string) =>
  `/funds/${encodeURIComponent(schemeCode)}/risk-metrics` as const;

export function useFundRisk(schemeCode: string) {
  return useQuery({
    queryKey: ['risk', schemeCode],
    queryFn: ({ signal }) => apiGet(path(schemeCode), { parse: parseFundRisk, signal }),
  });
}

export function useFalls(schemeCode: string, period: RiskPeriod) {
  return useQuery({
    queryKey: ['risk', schemeCode, 'falls', period],
    queryFn: ({ signal }) =>
      apiGet(`${path(schemeCode)}/drawdown`, { parse: parseFalls, params: { period }, signal }),
  });
}

/** Asks for nothing without codes. */
export function useComparedRisk(schemeCodes: readonly string[], period: RiskPeriod) {
  const codes = schemeCodes.join();
  return useQuery({
    queryKey: ['risk', 'compared', codes, period],
    queryFn: ({ signal }) =>
      apiGet('/funds/risk-metrics', {
        parse: parseComparedRisk,
        params: { schemeCodes: codes, period },
        signal,
      }),
    enabled: codes !== '',
    placeholderData: keepPreviousData,
  });
}
