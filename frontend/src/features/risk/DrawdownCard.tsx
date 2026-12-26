import { useState } from 'react';
import { Button } from '@/components/Button';
import { Card, CardHeader } from '@/components/Card';
import { LineChart } from '@/components/chart/LineChart';
import { DataTable } from '@/components/DataTable';
import { Pagination } from '@/components/Pagination';
import { ErrorState } from '@/components/PanelState';
import { LoadingState } from '@/components/Skeleton';
import { formatDay, formatWeight } from '@/lib/format';
import type { Drawdown, FallHistory, RiskPeriod } from './risk-data';
import { useFalls } from './use-risk';

const SIZES = [25, 50, 100] as const;

/** How far the NAV was below its highest value so far, day by day. */
export function DrawdownCard({ schemeCode, period }: { schemeCode: string; period: RiskPeriod }) {
  const { data, error, refetch } = useFalls(schemeCode, period);
  const [asTable, setAsTable] = useState(false);
  if (data?.falls.length === 0) return null;
  return (
    <Card>
      <CardHeader
        title="Fall from the previous peak"
        description="How far each NAV was below the highest one so far in this period. At 0% the NAV was at a new high. A peak from before the period does not count."
        aside={
          data && (
            <Button variant="quiet" onClick={() => setAsTable(!asTable)}>
              {asTable ? 'View as chart' : 'View as table'}
            </Button>
          )
        }
      />
      {data ? (
        <div className="grid grid-cols-1 gap-3.5">
          {data.drawdown && <p className="font-semibold">{describeDrawdown(data.drawdown)}</p>}
          {asTable ? (
            <FallTable falls={data.falls} />
          ) : (
            <LineChart
              label="Fall from the previous peak. Use the arrow keys to move between days."
              points={data.falls}
              formatValue={formatWeight}
              formatNumber={(value) => `${value.toFixed(1)}%`}
              unit="Percent below the peak"
              zeroLine
            />
          )}
        </div>
      ) : error ? (
        <ErrorState error={error} onRetry={() => void refetch()} />
      ) : (
        <LoadingState label="falls" rows={6} />
      )}
    </Card>
  );
}

function describeDrawdown({ percent, peakDate, lowDate, recoveredDate }: Drawdown): string {
  if (!peakDate || !lowDate) return 'The NAV never fell below an earlier one in this period.';
  const fall = `The largest fall was ${formatWeight(percent)}, from ${formatDay(peakDate)} to ${formatDay(lowDate)}.`;
  return recoveredDate
    ? `${fall} The NAV was back at that peak on ${formatDay(recoveredDate)}.`
    : `${fall} It was not back at that peak by the end of the period.`;
}

/** Newest first. */
function FallTable({ falls }: { falls: FallHistory['falls'] }) {
  const [page, setPage] = useState(1);
  const [size, setSize] = useState<number>(SIZES[0]);
  const newestFirst = falls.toReversed();
  return (
    <>
      <DataTable
        caption="Fall from the previous peak by day"
        columns={[
          { id: 'day', header: 'NAV date', cell: ({ at }) => formatDay(at) },
          {
            id: 'fall',
            header: 'Below the peak',
            numeric: true,
            cell: ({ value }) => formatWeight(value),
          },
        ]}
        rows={newestFirst.slice((page - 1) * size, page * size)}
        rowKey={({ at }) => at}
      />
      <Pagination
        page={page}
        size={size}
        total={falls.length}
        sizes={SIZES}
        onPageChange={setPage}
        onSizeChange={(next) => {
          setSize(next);
          setPage(1);
        }}
      />
    </>
  );
}
