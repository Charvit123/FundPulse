import type { ReactNode } from 'react';
import { Badge } from '@/components/Badge';
import { Card, CardHeader, EstimateCard } from '@/components/Card';
import { Notice } from '@/components/Notice';
import { ErrorState, UnavailableState } from '@/components/PanelState';
import { LoadingState } from '@/components/Skeleton';
import { formatDay, formatIstDate, formatIstTime, formatCoverage } from '@/lib/format';
import { toneOf, unavailableTexts, withheldTexts } from './describe-estimate';
import type { EstimateBasis, EstimateDetail, FundEstimate } from './estimate-data';
import { EstimateStatus } from './EstimateStatus';
import { IndicativeNavValue } from './IndicativeNavValue';

interface IndicativeNavCardProps {
  data: EstimateDetail | undefined;
  error: unknown;
  onRetry: () => void;
  /** Controls or links below the estimate. */
  children?: ReactNode;
}

const TITLE = 'Indicative NAV';

export function IndicativeNavCard({ data, error, onRetry, children }: IndicativeNavCardProps) {
  if (!data) {
    return (
      <Card>
        <CardHeader title={TITLE} />
        {error ? <ErrorState error={error} onRetry={onRetry} /> : <LoadingState label="estimate" />}
      </Card>
    );
  }
  const { estimate, demo, sources } = data;
  if (estimate.status === 'UNAVAILABLE') {
    return (
      <Card>
        <CardHeader title={TITLE} />
        <UnavailableState
          title="No estimate is available"
          description={unavailableTexts[estimate.reason].long}
        />
      </Card>
    );
  }
  return (
    <EstimateCard tone={toneOf(estimate)}>
      <CardHeader
        title={TITLE}
        description="An estimate, not an official NAV"
        aside={
          <span className="flex flex-wrap gap-2">
            <Badge tone="gold">{demo ? 'Demo data, not a real estimate' : 'Estimate'}</Badge>
            <EstimateStatus estimate={estimate} />
          </span>
        }
      />
      <div className="grid gap-3.5">
        <Result estimate={estimate} />
        {estimate.basis.freshness === 'STALE' && (
          <p className="font-semibold">
            These prices are too old to say how the fund is moving now.
          </p>
        )}
        {Boolean(error) && (
          <Notice tone="warning" live title="The estimate could not be refreshed">
            It may be out of date.
          </Notice>
        )}
        <Facts basis={estimate.basis} method={estimate.method} sources={sources} />
        {children}
      </div>
    </EstimateCard>
  );
}

function Result({ estimate }: { estimate: Exclude<FundEstimate, { status: 'UNAVAILABLE' }> }) {
  if (estimate.status !== 'WITHHELD') return <IndicativeNavValue estimate={estimate} />;
  const { short, long } = withheldTexts[estimate.reason];
  return (
    <div>
      <p className="font-serif text-title font-semibold">Estimate withheld: {short}</p>
      <p className="max-w-[65ch]">{long}</p>
    </div>
  );
}

function Facts({
  basis,
  method,
  sources,
}: {
  basis: EstimateBasis;
  method: string;
  sources: readonly string[];
}) {
  const { oldestPriceAt, newestPriceAt, portfolioDate, coveragePercent, priceDelayMinutes } = basis;
  const facts: [string, ReactNode][] = [
    [
      'Coverage',
      coveragePercent &&
        `${formatCoverage(coveragePercent)} of the shares, by weight, have a price`,
    ],
    ['Portfolio disclosed for', portfolioDate && formatDay(portfolioDate)],
    [
      'Price times',
      oldestPriceAt &&
        newestPriceAt &&
        `${formatIstTime(oldestPriceAt)} to ${formatIstTime(newestPriceAt)}, ${formatIstDate(newestPriceAt)}` +
          (priceDelayMinutes > 0 ? `. The source is ${priceDelayMinutes} minutes behind` : ''),
    ],
    [
      'Calculated',
      `${formatIstDate(basis.calculatedAt)}, ${formatIstTime(basis.calculatedAt)}, with method ${method}`,
    ],
  ];
  return (
    <div className="grid gap-2 text-note">
      <dl className="grid gap-x-6 gap-y-2 tablet:grid-cols-2">
        {facts.map(([name, value]) => (
          <div key={name}>
            <dt className="text-muted">{name}</dt>
            <dd className="font-semibold">{value ?? 'Not available'}</dd>
          </div>
        ))}
      </dl>
      <p className="text-muted">{sources.join('. ')}</p>
    </div>
  );
}
