import { useSearchParams } from 'react-router';
import { ButtonLink } from '@/components/Button';
import { estimatePath } from '@/features/funds/describe-fund';
import { IndicativeNavCard } from '@/features/indicative-nav/IndicativeNavCard';
import { useEstimate } from '@/features/indicative-nav/use-estimates';
import { HISTORY_SIZES } from '@/features/official-nav/nav-data';
import { NavHistoryCard } from '@/features/official-nav/NavHistoryCard';
import { OfficialNavCard } from '@/features/official-nav/OfficialNavCard';
import { useFundContext } from './fund-context';

export function FundOverview() {
  const { schemeCode } = useFundContext();
  const { data, error, refetch } = useEstimate(schemeCode, { refreshes: false });
  const [params, setParams] = useSearchParams();
  const page = /^[1-9]\d{0,4}$/.test(params.get('page') ?? '') ? Number(params.get('page')) : 1;
  const size = HISTORY_SIZES.find((option) => String(option) === params.get('size')) ?? 25;

  return (
    <>
      <div className="grid grid-cols-1 items-start gap-4.5 desktop:grid-cols-2">
        <OfficialNavCard schemeCode={schemeCode} />
        <IndicativeNavCard data={data} error={error} onRetry={() => void refetch()}>
          <ButtonLink
            to={estimatePath(schemeCode)}
            variant="secondary"
            className="justify-self-start"
          >
            See what is behind it
          </ButtonLink>
        </IndicativeNavCard>
      </div>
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
