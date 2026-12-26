import { useMemo, useState } from 'react';
import { Button } from '@/components/Button';
import { CardHeader, EstimateCard } from '@/components/Card';
import { LineChart } from '@/components/chart/LineChart';
import { DataTable, type Column } from '@/components/DataTable';
import { ErrorState } from '@/components/PanelState';
import { ReturnValue } from '@/components/ReturnValue';
import { LoadingState } from '@/components/Skeleton';
import { formatDay, formatIstTime, formatPercent, formatCoverage } from '@/lib/format';
import type { EstimateBasis, EstimatePoint } from './estimate-data';
import { toChartPoints } from './estimate-chart';
import { Est } from './IndicativeNavValue';
import { useEstimateDay } from './use-estimates';

interface EstimateDayCardProps {
  schemeCode: string;
  basis: EstimateBasis;
}

/** The estimates that were stored during one session. Nothing between them is filled in. */
export function EstimateDayCard({ schemeCode, basis }: EstimateDayCardProps) {
  const { data, error, refetch } = useEstimateDay(schemeCode, basis.tradeDate, basis.valuationAt);
  return (
    <EstimateCard tone={basis.freshness === 'STALE' ? 'stale' : 'current'}>
      <CardHeader
        title="Estimates of the day"
        description={`Estimated movement on ${formatDay(basis.tradeDate)}, since the previous close. Gaps are times without an estimate.`}
      />
      {data ? (
        <Day points={data.points} />
      ) : error ? (
        <ErrorState error={error} onRetry={() => void refetch()} />
      ) : (
        <LoadingState label="estimates of the day" rows={5} />
      )}
    </EstimateCard>
  );
}

const columns: Column<EstimatePoint>[] = [
  {
    id: 'time',
    header: 'Prices up to',
    cell: ({ valuationAt }) => formatIstTime(new Date(valuationAt)),
  },
  {
    id: 'change',
    header: 'Estimated movement',
    numeric: true,
    cell: ({ changePercent }) =>
      changePercent ? (
        <>
          <ReturnValue percent={changePercent} /> <Est />
        </>
      ) : (
        'Withheld'
      ),
  },
  {
    id: 'coverage',
    header: 'Coverage',
    numeric: true,
    cell: ({ coveragePercent }) => coveragePercent && formatCoverage(coveragePercent),
  },
];

function Day({ points }: { points: readonly EstimatePoint[] }) {
  const [showsTable, setShowsTable] = useState(false);
  const chartPoints = useMemo(() => toChartPoints(points), [points]);
  if (chartPoints.length === 0) return <p>Every estimate of this day was withheld.</p>;
  return (
    <div className="grid grid-cols-1 gap-3.5">
      <LineChart
        label="Estimated movement during the day. Use the arrow keys to move between estimates."
        points={chartPoints}
        formatValue={(value) => `${formatPercent(value)} est.`}
        formatNumber={(value) => formatPercent(value.toFixed(4))}
        unit="Percent"
        zeroLine
      />
      <Button
        variant="secondary"
        className="justify-self-start"
        aria-expanded={showsTable}
        onClick={() => setShowsTable(!showsTable)}
      >
        {showsTable ? 'Hide the table' : 'View as table'}
      </Button>
      {showsTable && (
        <DataTable
          caption="Estimates of the day"
          columns={columns}
          rows={[...points].reverse()}
          rowKey={({ valuationAt }) => valuationAt}
        />
      )}
    </div>
  );
}
