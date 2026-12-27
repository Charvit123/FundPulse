import { useState } from 'react';
import { ContributionSection } from '@/features/indicative-nav/ContributionSection';
import { EstimateDayCard } from '@/features/indicative-nav/EstimateDayCard';
import { EstimateNotes } from '@/features/indicative-nav/EstimateNotes';
import { IndicativeNavCard } from '@/features/indicative-nav/IndicativeNavCard';
import { PauseButton } from '@/features/indicative-nav/PauseButton';
import { useEstimate } from '@/features/indicative-nav/use-estimates';
import { OfficialNavCard } from '@/features/official-nav/OfficialNavCard';
import { useFundContext } from './fund-context';

/** The estimate of one plan beside its official NAV, and everything behind it. */
export function FundEstimate() {
  const { schemeCode } = useFundContext();
  const [paused, setPaused] = useState(false);
  const { data, error, refetch } = useEstimate(schemeCode, { refreshes: !paused });
  const estimate = data?.estimate;

  return (
    <>
      <div className="grid grid-cols-1 items-start gap-4.5 desktop:grid-cols-2">
        <IndicativeNavCard data={data} error={error} onRetry={() => void refetch()}>
          <PauseButton paused={paused} onChange={setPaused} />
        </IndicativeNavCard>
        <OfficialNavCard schemeCode={schemeCode} />
      </div>
      {data && estimate && estimate.status !== 'UNAVAILABLE' && (
        <>
          <EstimateDayCard schemeCode={schemeCode} basis={estimate.basis} />
          <ContributionSection schemeCode={schemeCode} basis={estimate.basis} />
          <EstimateNotes schemeCode={schemeCode} estimate={estimate} unverified={data.unverified} />
        </>
      )}
    </>
  );
}
