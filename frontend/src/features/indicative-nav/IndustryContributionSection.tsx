import { useState } from 'react';
import { Badge } from '@/components/Badge';
import { Button } from '@/components/Button';
import { CardHeader, EstimateCard } from '@/components/Card';
import { Notice } from '@/components/Notice';
import { ErrorState } from '@/components/PanelState';
import { PointsValue, ReturnValue } from '@/components/ReturnValue';
import { LoadingState } from '@/components/Skeleton';
import { formatWeight } from '@/lib/format';
import type { ContributionParts, IndustryContribution } from './contribution-data';
import { ContributionOrigin } from './ContributionOrigin';
import { ContributionRow } from './ContributionRow';
import { noContributionsTexts, toneOf } from './describe-estimate';
import type { EstimateBasis } from './estimate-data';
import { useContributions } from './use-estimates';

const TITLE = 'Estimated contribution by sector';
const SHOWN = 10;

interface IndustryContributionSectionProps {
  schemeCode: string;
  basis: EstimateBasis;
}

/** The contributions of the shares, added up by the industry names of the fund house. */
export function IndustryContributionSection({
  schemeCode,
  basis,
}: IndustryContributionSectionProps) {
  const { data, error, refetch } = useContributions(schemeCode, basis.valuationAt);
  if (!data) {
    return (
      <EstimateCard tone="withheld">
        <CardHeader title={TITLE} />
        {error ? (
          <ErrorState error={error} onRetry={() => void refetch()} />
        ) : (
          <LoadingState label="contributions by sector" rows={5} />
        )}
      </EstimateCard>
    );
  }
  const { parts, estimate, demo } = data;
  const reason =
    typeof parts === 'string'
      ? noContributionsTexts[parts]
      : parts.industries === null
        ? 'Less than 95% of the shares, by weight, have a sector in the portfolio. Any of the others could change these figures, so none are shown.'
        : null;
  return (
    <EstimateCard tone={reason === null ? toneOf(estimate) : 'withheld'}>
      <CardHeader
        title={TITLE}
        description="In percentage points of the fund. Indian shares only, because foreign shares have no price here."
        aside={<Badge tone="gold">{demo ? 'Demo data, not a real estimate' : 'Estimate'}</Badge>}
      />
      <div className="grid gap-4.5">
        {Boolean(error) && (
          <Notice tone="warning" live title="The contributions could not be refreshed">
            They may be out of date.
          </Notice>
        )}
        <ContributionOrigin data={data} />
        {typeof parts !== 'string' && parts.industries !== null ? (
          <Industries parts={parts} industries={parts.industries} />
        ) : (
          <p>{reason}</p>
        )}
      </div>
    </EstimateCard>
  );
}

function Industries({
  parts,
  industries,
}: {
  parts: ContributionParts;
  industries: readonly IndustryContribution[];
}) {
  const [showsAll, setShowsAll] = useState(false);
  const priced = industries.flatMap((industry) =>
    industry.contributionPercent === null
      ? []
      : [{ ...industry, contributionPercent: industry.contributionPercent }],
  );
  const size = (percent: string) => Math.abs(Number(percent));
  // The largest movements decide what is shown first. The order from rise to fall stays.
  const largest = [...priced]
    .sort((a, b) => size(b.contributionPercent) - size(a.contributionPercent))
    .slice(0, SHOWN);
  const shown = showsAll ? priced : priced.filter((industry) => largest.includes(industry));
  const withoutPrice = industries.filter((industry) => industry.contributionPercent === null);
  const longest = Math.max(
    size(parts.assumedPercent),
    ...priced.map(({ contributionPercent }) => size(contributionPercent)),
  );
  return (
    <>
      <ul className="grid gap-x-9 gap-y-3 desktop:grid-cols-2">
        {shown.map(
          ({ name, contributionPercent, changePercent, weightPercent, pricedWeightPercent }) => (
            <ContributionRow
              key={name}
              name={name ?? 'Shares without a sector'}
              detail={
                changePercent ? (
                  <>
                    {formatWeight(weightPercent)} of the fund, average price{' '}
                    <ReturnValue percent={changePercent} />
                  </>
                ) : (
                  `${formatWeight(weightPercent)} of the fund, but only ${formatWeight(pricedWeightPercent)} has a usable price`
                )
              }
              points={contributionPercent}
              longest={longest}
            />
          ),
        )}
        {Number(parts.missingWeightPercent) !== 0 && (
          <ContributionRow
            name="Assumed for shares without a usable price"
            detail={`${formatWeight(parts.missingWeightPercent)} of the fund, not part of any sector here`}
            points={parts.assumedPercent}
            longest={longest}
            assumed
          />
        )}
      </ul>
      {priced.length > SHOWN && (
        <Button
          variant="quiet"
          className="justify-self-start"
          onClick={() => setShowsAll(!showsAll)}
        >
          {showsAll ? `Show the ${SHOWN} largest` : `Show all ${priced.length}`}
        </Button>
      )}
      {withoutPrice.length > 0 && (
        <p className="text-note text-muted">
          No share with a usable price:{' '}
          {withoutPrice.map(({ name }) => name ?? 'shares without a sector').join(', ')}.
        </p>
      )}
      <p className="flex items-baseline justify-between gap-3 border-t border-line pt-3">
        <span className="font-semibold">Total, equal to the estimated movement</span>
        <PointsValue points={parts.totalPercent} className="text-title" />
      </p>
    </>
  );
}
