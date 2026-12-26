import type { SortDirection } from '@/lib/sort-rows';

export const PAGE_SIZES = [25, 50, 100] as const;
const DEFAULT_SIZE = PAGE_SIZES[0];
const MAX_TEXT = 100;
const LAST_PAGE = 100_001;

export const sortColumns = ['name', 'amc', 'category'] as const;
export type SortColumn = (typeof sortColumns)[number];

/** The filters. An empty string means that the filter is off. */
export interface ExplorerFilters {
  q: string;
  amc: string;
  category: string;
  plan: string;
  option: string;
  status: string;
}

export interface ExplorerSearch extends ExplorerFilters {
  sort: SortColumn;
  direction: SortDirection;
  /** Counted from 1, as in the address. The API counts from 0. */
  page: number;
  size: number;
}

export const planChoices = [
  { value: 'direct', label: 'Direct' },
  { value: 'regular', label: 'Regular' },
];
export const optionChoices = [
  { value: 'growth', label: 'Growth' },
  { value: 'idcw', label: 'IDCW' },
  { value: 'bonus', label: 'Bonus' },
];
export const statusChoices = [
  { value: 'active', label: 'Active' },
  { value: 'merged', label: 'Merged' },
  { value: 'closed', label: 'Closed' },
];

/** Reads the address. A value that is not valid is ignored, so an old or edited link still opens. */
export function readSearch(params: URLSearchParams): ExplorerSearch {
  const choice = (name: string, choices: readonly { value: string }[]) =>
    choices.find(({ value }) => value === params.get(name))?.value ?? '';
  const code = (name: string) => {
    const value = params.get(name) ?? '';
    return /^[a-z0-9-]{1,60}$/.test(value) ? value : '';
  };
  const page = params.get('page') ?? '';
  return {
    q: (params.get('q') ?? '').trim().slice(0, MAX_TEXT),
    amc: code('amc'),
    category: code('category'),
    plan: choice('plan', planChoices),
    option: choice('option', optionChoices),
    status: choice('status', statusChoices),
    sort: sortColumns.find((column) => column === params.get('sort')) ?? 'name',
    direction: params.get('direction') === 'desc' ? 'descending' : 'ascending',
    page: /^[1-9]\d{0,5}$/.test(page) ? Math.min(Number(page), LAST_PAGE) : 1,
    size: PAGE_SIZES.find((size) => String(size) === params.get('size')) ?? DEFAULT_SIZE,
  };
}

/** Leaves out defaults, so that a plain list has a plain address. */
export function writeSearch(search: ExplorerSearch): URLSearchParams {
  const { q, amc, category, plan, option, status, sort, direction, page, size } = search;
  const params = new URLSearchParams();
  for (const [name, value] of Object.entries({ q, amc, category, plan, option, status })) {
    if (value) params.set(name, value);
  }
  if (sort !== 'name') params.set('sort', sort);
  if (direction === 'descending') params.set('direction', 'desc');
  if (page > 1) params.set('page', String(page));
  if (size !== DEFAULT_SIZE) params.set('size', String(size));
  return params;
}

export function toApiParams(search: ExplorerSearch): Record<string, string | number | undefined> {
  return {
    q: search.q || undefined,
    amc: search.amc || undefined,
    category: search.category || undefined,
    plan: search.plan.toUpperCase() || undefined,
    option: search.option.toUpperCase() || undefined,
    status: search.status.toUpperCase() || undefined,
    sort: search.sort.toUpperCase(),
    direction: search.direction === 'ascending' ? 'ASC' : 'DESC',
    page: search.page - 1,
    size: search.size,
  };
}

export const noFilters: ExplorerFilters = {
  q: '',
  amc: '',
  category: '',
  plan: '',
  option: '',
  status: '',
};

export function hasFilters(search: ExplorerFilters): boolean {
  return Object.keys(noFilters).some((name) => search[name as keyof ExplorerFilters] !== '');
}
