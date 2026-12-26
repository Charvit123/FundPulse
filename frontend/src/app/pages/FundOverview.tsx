import { useSearchParams } from 'react-router';
import { HISTORY_SIZES } from '@/features/official-nav/nav-data';
import { NavHistoryCard } from '@/features/official-nav/NavHistoryCard';
import { OfficialNavCard } from '@/features/official-nav/OfficialNavCard';
import { useFundContext } from './fund-context';

export function FundOverview() {
  const { schemeCode } = useFundContext();
  const [params, setParams] = useSearchParams();
  const page = /^[1-9]\d{0,4}$/.test(params.get('page') ?? '') ? Number(params.get('page')) : 1;
  const size = HISTORY_SIZES.find((option) => String(option) === params.get('size')) ?? 25;

  return (
    <>
      <OfficialNavCard schemeCode={schemeCode} />
      <NavHistoryCard
        schemeCode={schemeCode}
        page={page}
        size={size}
        onChange={(change) => {
          const next = new URLSearchParams();
          const nextSize = change.size ?? size;
          if (change.page > 1) next.set('page', String(change.page));
          if (nextSize !== HISTORY_SIZES[0]) next.set('size', String(nextSize));
          setParams(next, { preventScrollReset: true });
        }}
      />
    </>
  );
}
