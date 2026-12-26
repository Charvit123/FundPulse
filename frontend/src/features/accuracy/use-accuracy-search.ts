import { useSearchParams } from 'react-router';
import { PLAN_LIST_SIZES, type ChangeParam } from '@/features/funds/use-plan-search';
import { ACCURACY_PERIODS, BASES, type AccuracyPeriod, type EstimateBasis } from './accuracy-data';

export interface AccuracySearch {
  /** Empty for all funds. */
  scheme: string;
  period: AccuracyPeriod;
  basis: EstimateBasis;
  /** Empty for all approved categories. */
  category: string;
  /** Empty for the version in use. */
  method: string;
  /** Counted from 1. */
  page: number;
  size: number;
}

/** The filters in the address. Values that cannot be right are ignored. */
export function useAccuracySearch() {
  const [params, setParams] = useSearchParams();
  const matching = (name: string, pattern: RegExp) => {
    const value = params.get(name) ?? '';
    return pattern.test(value) ? value : '';
  };
  const search: AccuracySearch = {
    scheme: matching('scheme', /^[A-Z0-9-]{1,20}$/),
    period: ACCURACY_PERIODS.find((value) => value === params.get('period')) ?? '3M',
    basis: BASES.find((value) => value === params.get('basis')) ?? 'LAST_INTRADAY',
    category: matching('category', /^[a-z0-9-]{1,60}$/),
    method: matching('method', /^[A-Z0-9-]{1,20}$/),
    page: Number(matching('page', /^[1-9]\d{0,3}$/) || 1),
    size:
      PLAN_LIST_SIZES.find((value) => String(value) === params.get('size')) ?? PLAN_LIST_SIZES[0],
  };
  const change: ChangeParam = (name, value) => {
    const next = new URLSearchParams(params);
    if (value) next.set(name, value);
    else next.delete(name);
    if (name !== 'page') next.delete('page');
    setParams(next, { preventScrollReset: name !== 'page' });
  };
  /** The address of one fund, or of all funds without a code, with the same other filters. */
  const linkTo = (schemeCode?: string) => {
    const next = new URLSearchParams(params);
    next.delete('page');
    if (schemeCode) next.set('scheme', schemeCode);
    else next.delete('scheme');
    return `/accuracy?${next.toString()}`;
  };
  return { search, change, linkTo };
}
