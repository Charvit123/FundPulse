import { CardHeader, EstimateCard } from '@/components/Card';
import { Badge } from '@/components/Badge';
import { Notice } from '@/components/Notice';
import { ErrorState } from '@/components/PanelState';
import { LoadingState } from '@/components/Skeleton';
import { ContributionList } from './ContributionList';
import { ContributionOrigin } from './ContributionOrigin';
import { ContributionTable, MissingShares } from './ContributionTable';
import { noContributionsTexts, toneOf } from './describe-estimate';
import type { EstimateBasis } from './estimate-data';
import { useContributions } from './use-estimates';

const TITLE = 'Estimated contribution by share';

interface ContributionSectionProps {
  schemeCode: string;
  basis: EstimateBasis;
}

/** Which shares moved the estimate, and which could not be used. */
export function ContributionSection({ schemeCode, basis }: ContributionSectionProps) {
  const { data, error, refetch } = useContributions(schemeCode, basis.valuationAt);
  if (!data) {
    return (
      <EstimateCard tone="withheld">
        <CardHeader title={TITLE} />
        {error ? (
          <ErrorState error={error} onRetry={() => void refetch()} />
        ) : (
          <LoadingState label="contributions" rows={6} />
        )}
      </EstimateCard>
    );
  }
  const { parts, missing } = data;
  const isShown = typeof parts !== 'string';
  return (
    <>
      <EstimateCard tone={isShown ? toneOf(data.estimate) : 'withheld'}>
        <CardHeader
          title={TITLE}
          description="In percentage points of the fund: the weight of a share times its price change since the previous close."
          aside={
            <Badge tone="gold">{data.demo ? 'Demo data, not a real estimate' : 'Estimate'}</Badge>
          }
        />
        <div className="grid gap-4.5">
          {Boolean(error) && (
            <Notice tone="warning" live title="The contributions could not be refreshed">
              They may be older than the estimate above.
            </Notice>
          )}
          <ContributionOrigin data={data} />
          {isShown ? <ContributionList parts={parts} /> : <p>{noContributionsTexts[parts]}</p>}
        </div>
      </EstimateCard>
      {isShown && <ContributionTable shares={parts.all} />}
      {missing.length > 0 && <MissingShares shares={missing} parts={isShown ? parts : null} />}
    </>
  );
}
