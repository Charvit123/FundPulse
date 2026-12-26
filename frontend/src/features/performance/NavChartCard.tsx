import { useMemo, useState } from 'react';
import { Badge } from '@/components/Badge';
import { Button } from '@/components/Button';
import { Card, CardHeader } from '@/components/Card';
import { LineChart } from '@/components/chart/LineChart';
import { ChoiceBar } from '@/components/ChoiceBar';
import { Notice } from '@/components/Notice';
import { ErrorState, UnavailableState } from '@/components/PanelState';
import { LoadingState } from '@/components/Skeleton';
import { formatDay } from '@/lib/format';
import { chartPeriods, chartStart, type ChartPeriod } from './chart-period';
import { DailyNavTable } from './DailyNavTable';
import { describeUnavailable } from './describe-performance';
import type { NavSeries } from './performance-data';
import { useNavSeries } from './use-performance';

interface NavChartCardProps {
  schemeCode: string;
  period: ChartPeriod;
  onPeriodChange: (period: ChartPeriod) => void;
}

export function NavChartCard({ schemeCode, period, onPeriodChange }: NavChartCardProps) {
  const { data, error, refetch } = useNavSeries(schemeCode);
  return (
    <Card>
      <CardHeader
        title="Official NAV over time"
        description="Published values only. Days without a NAV are left out, and longer gaps stay open."
        aside={data?.demo && <Badge tone="gold">Demo data, not real NAVs</Badge>}
      />
      {!data ? (
        error ? (
          <ErrorState error={error} onRetry={() => void refetch()} />
        ) : (
          <LoadingState label="NAV chart" rows={6} />
        )
      ) : data.navs.length === 0 ? (
        <UnavailableState {...describeUnavailable('NO_NAV')} />
      ) : (
        <div className="grid grid-cols-1 gap-3.5">
          {error && (
            <Notice tone="warning" live title="The chart could not be refreshed">
              It may be out of date.
            </Notice>
          )}
          <NavChart {...{ schemeCode, period, onPeriodChange }} series={data} />
        </div>
      )}
    </Card>
  );
}

function NavChart({
  schemeCode,
  period,
  onPeriodChange,
  series,
}: NavChartCardProps & { series: NavSeries }) {
  const [asTable, setAsTable] = useState(false);
  const { navs, sources } = series;
  const firstDay = navs[0]!.navDate;
  const lastDay = navs.at(-1)!.navDate;
  const from = chartStart(period, lastDay);
  const points = useMemo(
    () =>
      navs
        .filter(({ navDate }) => !from || navDate >= from)
        .map(({ navDate, value }) => ({ day: navDate, value })),
    [navs, from],
  );

  return (
    <>
      <div className="flex flex-wrap items-center justify-between gap-3">
        <ChoiceBar
          label="Period of the chart"
          choices={chartPeriods}
          value={period}
          onChange={onPeriodChange}
        />
        <Button variant="quiet" onClick={() => setAsTable(!asTable)}>
          {asTable ? 'View as chart' : 'View as table'}
        </Button>
      </div>
      {from && firstDay > from && (
        <p className="text-note text-muted">
          NAVs start on {formatDay(firstDay)}, so this is less than the chosen period.
        </p>
      )}
      {asTable ? (
        <DailyNavTable key={`${schemeCode} ${from}`} schemeCode={schemeCode} from={from} />
      ) : (
        <LineChart
          label="Official NAV over time. Use the arrow keys to move between days."
          points={points}
          formatValue={(value) => `₹${value}`}
          formatNumber={(value) => value.toFixed(2)}
          unit="Rupees per unit"
        />
      )}
      <p className="text-note text-muted">{sources.join('. ')}</p>
    </>
  );
}
