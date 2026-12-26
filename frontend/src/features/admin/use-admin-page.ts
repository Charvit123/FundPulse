import { useSearchParams } from 'react-router';

export const PAGE_SIZES = [25, 50, 100] as const;
/** The server puts the runs of all jobs in order for each page, so it limits how far back this goes. */
export const LAST_PAGE = 100;

/** Filters and the page in the address. Values that cannot be right are ignored. */
export function useAdminPage() {
  const [params, setParams] = useSearchParams();
  const page = Number(/^[1-9]\d{0,2}$/.exec(params.get('page') ?? '')?.[0] ?? 1);
  const change = (name: string, value: string | null) => {
    const next = new URLSearchParams(params);
    if (value) next.set(name, value);
    else next.delete(name);
    if (name !== 'page') next.delete('page');
    setParams(next, { preventScrollReset: true });
  };
  return {
    params,
    change,
    page: Math.min(page, LAST_PAGE),
    size: PAGE_SIZES.find((value) => String(value) === params.get('size')) ?? PAGE_SIZES[0],
  };
}
