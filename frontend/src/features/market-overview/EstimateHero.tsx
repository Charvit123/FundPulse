import { useMemo, useState } from 'react';
import { EstimateBadge } from '@/components/EstimateBadge';
import { StatusBadge } from '@/components/Badge';
import { Button } from '@/components/Button';
import { EstimateCard } from '@/components/Card';
import { LineChart } from '@/components/chart/LineChart';
import { DataTable, type Column } from '@/components/DataTable';
import { ReturnValue } from '@/components/ReturnValue';
import { toChartPoints } from '@/features/indicative-nav/estimate-chart';
import { Est } from '@/features/indicative-nav/IndicativeNavValue';
import { PauseButton } from '@/features/indicative-nav/PauseButton';
import { formatDay, formatIstDate, formatIstTime, formatPercent } from '@/lib/format';
import { formatEstimate, headline } from './describe-overview';
import type { MarketEstimates, MedianPoint } from './overview-data';

interface EstimateHeroProps {
  estimates: MarketEstimates;
  /** Today in India. */
  today: string;
  paused: boolean;
  onPause: (paused: boolean) => void;
  unverified: boolean;
}

/** What the estimates of all funds show together, with the median fund through the day. */
export function EstimateHero({ estimates, unverified, today, paused, onPause }: EstimateHeroProps) {
  const { basis, demo, day, medianPercent } = estimates;
  const { valuationAt, calculatedAt, priceDelayMinutes, freshness, tradeDate } = basis;
  const [showsTable, setShowsTable] = useState(false);
  const points = useMemo(
    () => toChartPoints(day.map((point) => ({ ...point, coveragePercent: null }))),
    [day],
  );
  return (
    <EstimateCard
      tone={freshness === 'STALE' ? 'stale' : medianPercent === null ? 'withheld' : 'current'}
      className="h-full"
    >
      <div className="grid grid-cols-1 gap-3.5">
        <div className="flex flex-wrap items-center gap-x-3 gap-y-1.5">
          <EstimateBadge demo={demo} unverified={unverified} />
          {freshness === 'STALE' && <StatusBadge status="STALE" />}
          <p className="text-note text-muted">
            Prices to {formatIstTime(valuationAt)}, calculated{' '}
            {formatIstDate(calculatedAt) === formatDay(tradeDate)
              ? formatIstTime(calculatedAt)
              : `${formatIstDate(calculatedAt)}, ${formatIstTime(calculatedAt)}`}
            {priceDelayMinutes > 0 && `. Delayed by at least ${priceDelayMinutes} min`}
          </p>
        </div>
        <div>
          <h2 className="max-w-[22ch] font-serif text-headline font-semibold tracking-tight text-balance">
            {headline(estimates, today)}
          </h2>
          {medianPercent !== null && (
            <p className="mt-2 text-muted">
              Movement of the median fund since the previous close
              {points.length === 0 && (
                <>
                  : <ReturnValue percent={medianPercent} /> <Est />
                </>
              )}
            </p>
          )}
        </div>
        {points.length > 0 && (
          <LineChart
            label="Median estimated movement of all funds during the day. Use the arrow keys to move between times."
            points={points}
            formatValue={formatEstimate}
            formatNumber={(value) => formatPercent(value.toFixed(4))}
            unit="Median fund, percent"
            zeroLine
          />
        )}
        <div className="flex flex-wrap gap-2.5">
          {points.length > 0 && (
            <Button
              variant="secondary"
              aria-expanded={showsTable}
              onClick={() => setShowsTable(!showsTable)}
            >
              {showsTable ? 'Hide the table' : 'View as table'}
            </Button>
          )}
          <PauseButton paused={paused} onChange={onPause} />
        </div>
        {showsTable && points.length > 0 && (
          <DataTable
            caption="Median estimated movement during the day"
            columns={columns}
            rows={[...day].reverse()}
            rowKey={(point) => point.valuationAt}
          />
        )}
      </div>
    </EstimateCard>
  );
}

const columns: Column<MedianPoint>[] = [
  {
    id: 'time',
    header: 'Prices up to',
    cell: ({ valuationAt }) => formatIstTime(new Date(valuationAt)),
  },
  {
    id: 'median',
    header: 'Median fund',
    numeric: true,
    cell: ({ changePercent }) => (
      <>
        <ReturnValue percent={changePercent} /> <Est />
      </>
    ),
  },
  { id: 'funds', header: 'Funds with an estimate', numeric: true, cell: ({ funds }) => funds },
];
