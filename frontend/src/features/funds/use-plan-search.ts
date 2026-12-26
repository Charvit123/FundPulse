import { useSearchParams } from 'react-router';
import { noFilters, type ExplorerSearch } from './explorer-search';
import type { FundList } from './fund-data';

export const ALL_CATEGORIES = 'all';
export const PLAN_LIST_SIZES = [25, 50] as const;

export type ChangeParam = (name: string, value: string) => void;

/** One Growth plan of a fund, for tables that have a row for each fund. */
export interface PlanRow {
  schemeCode: string;
  fundName: string;
  amcName: string;
}

/**
 * The filters in the address, for pages that show one Growth plan of each fund.
 *
 * @param defaultCategory used when the address has none
 */
export function usePlanSearch(defaultCategory: string) {
  const [params, setParams] = useSearchParams();
  const code = (name: string) => {
    const value = params.get(name) ?? '';
    return /^[a-z0-9-]{1,60}$/.test(value) ? value : '';
  };
  const category = code('category') || defaultCategory;
  const search: ExplorerSearch = {
    ...noFilters,
    category: category === ALL_CATEGORIES ? '' : category,
    amc: code('amc'),
    plan: params.get('plan') === 'regular' ? 'regular' : 'direct',
    option: 'growth',
    sort: 'name',
    direction: 'ascending',
    page: /^[1-9]\d{0,4}$/.test(params.get('page') ?? '') ? Number(params.get('page')) : 1,
    size: PLAN_LIST_SIZES.find((size) => String(size) === params.get('size')) ?? PLAN_LIST_SIZES[0],
  };
  const change: ChangeParam = (name, value) => {
    const next = new URLSearchParams(params);
    if (value) next.set(name, value);
    else next.delete(name);
    if (name !== 'page') next.delete('page');
    setParams(next, { preventScrollReset: name !== 'page' });
  };
  return { search, change };
}

export function toPlanRows(list: FundList | undefined): PlanRow[] {
  return (
    list?.funds.flatMap((fund) =>
      fund.plans.map(({ schemeCode }) => ({
        schemeCode,
        fundName: fund.name,
        amcName: fund.amcName,
      })),
    ) ?? []
  );
}
