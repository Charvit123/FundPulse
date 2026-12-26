import { CardHeader, EstimateCard } from '@/components/Card';
import { Badge } from '@/components/Badge';
import { Notice } from '@/components/Notice';
import { ErrorState } from '@/components/PanelState';
import { LoadingState } from '@/components/Skeleton';
import { formatCoverage, formatDay, formatIstDate, formatIstTime } from '@/lib/format';
import { ContributionList } from './ContributionList';
import { ContributionTable, MissingShares } from './ContributionTable';
import type { Contributions } from './contribution-data';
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
          <Origin data={data} />
          {isShown ? <ContributionList parts={parts} /> : <p>{noContributionsTexts[parts]}</p>}
        </div>
      </EstimateCard>
      {isShown && <ContributionTable shares={parts.all} />}
      {missing.length > 0 && <MissingShares shares={missing} parts={isShown ? parts : null} />}
    </>
  );
}

/** What the figures are based on. A contribution must not look like a trade of the fund manager. */
function Origin({ data: { estimate, sources } }: { data: Contributions }) {
  if (estimate.status === 'UNAVAILABLE') return null;
  const { portfolioDate, newestPriceAt, coveragePercent, freshness } = estimate.basis;
  return (
    <div className="grid max-w-[92ch] gap-1 text-note text-muted">
      {portfolioDate && (
        <p>
          These are estimates from the portfolio disclosed for {formatDay(portfolioDate)}
          {newestPriceAt &&
            ` and prices up to ${formatIstTime(newestPriceAt)}, ${formatIstDate(newestPriceAt)}`}
          . They do not show what the fund manager holds, buys or sells now.
        </p>
      )}
      {freshness === 'STALE' && (
        <p className="font-semibold text-ink">
          These prices are too old to say which shares move the fund now.
        </p>
      )}
      {coveragePercent && (
        <p>{formatCoverage(coveragePercent)} of the shares, by weight, have a usable price.</p>
      )}
      <p>{sources.join('. ')}</p>
    </div>
  );
}
