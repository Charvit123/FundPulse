import { ButtonLink } from '@/components/Button';
import { Card } from '@/components/Card';
import { Notice } from '@/components/Notice';
import { ErrorState, UnavailableState } from '@/components/PanelState';
import { LoadingState } from '@/components/Skeleton';
import { sectorsOfPath } from '@/features/comparison/comparison-search';
import { holdingsPath } from '@/features/funds/describe-fund';
import { unavailableTexts } from '@/features/holdings/describe-holdings';
import { IndustryContributionSection } from '@/features/indicative-nav/IndustryContributionSection';
import { useEstimate } from '@/features/indicative-nav/use-estimates';
import { SectorTable, SectorWeightsCard } from '@/features/sectors/FundSectorCards';
import { useFundSectors } from '@/features/sectors/use-sectors';
import { useFundContext } from './fund-context';

/** The sectors of a fund's latest disclosed portfolio, and what each of them adds to the estimate. */
export function FundSectors() {
  const { schemeCode } = useFundContext();
  const { data, error, refetch } = useFundSectors(schemeCode);
  const estimate = useEstimate(schemeCode, { refreshes: true }).data?.estimate;

  if (!data) {
    return (
      <Card>
        {error ? (
          <ErrorState error={error} onRetry={() => void refetch()} />
        ) : (
          <LoadingState label="sectors" rows={6} />
        )}
      </Card>
    );
  }
  const { portfolio } = data;
  if (typeof portfolio === 'string') {
    return (
      <Card>
        <UnavailableState {...unavailableTexts[portfolio]} />
      </Card>
    );
  }
  return (
    <>
      {error && (
        <Notice tone="warning" live title="The sectors could not be refreshed">
          They may be out of date.
        </Notice>
      )}
      <SectorWeightsCard data={data} portfolio={portfolio} />
      {estimate && estimate.status !== 'UNAVAILABLE' && (
        <IndustryContributionSection schemeCode={schemeCode} basis={estimate.basis} />
      )}
      <SectorTable data={data} asOfDate={portfolio.asOfDate} />
      <div className="flex flex-wrap gap-3">
        <ButtonLink to={sectorsOfPath([schemeCode])} variant="secondary">
          Compare sectors with other funds
        </ButtonLink>
        <ButtonLink to={`${holdingsPath(schemeCode)}?view=changes`} variant="quiet">
          Choose other dates
        </ButtonLink>
      </div>
    </>
  );
}
