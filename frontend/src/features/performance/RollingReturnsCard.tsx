import { useMemo, useState } from 'react';
import { Button } from '@/components/Button';
import { Card, CardHeader } from '@/components/Card';
import { LineChart } from '@/components/chart/LineChart';
import { ChoiceBar } from '@/components/ChoiceBar';
import { DataTable, type Column } from '@/components/DataTable';
import { Notice } from '@/components/Notice';
import { Pagination } from '@/components/Pagination';
import { ErrorState, UnavailableState } from '@/components/PanelState';
import { LoadingState } from '@/components/Skeleton';
import { formatDay, formatPercent } from '@/lib/format';
import { describeUnavailable, LARGE_CHANGE } from './describe-performance';
import {
  ROLLING_WINDOWS,
  type RollingPoint,
  type RollingReturns,
  type RollingWindow,
} from './performance-data';
import { ReturnValue } from '@/components/ReturnValue';
import { useRollingReturns } from './use-performance';

const windowNames: Record<RollingWindow, string> = {
  '1Y': '1 year',
  '3Y': '3 years',
  '5Y': '5 years',
};
const windowChoices = ROLLING_WINDOWS.map((value) => ({ value, label: windowNames[value] }));
const SIZES = [25, 50, 100] as const;

const columns: Column<RollingPoint>[] = [
  { id: 'end', header: 'To', cell: ({ endDate }) => formatDay(endDate) },
  { id: 'start', header: 'From', cell: ({ startDate }) => formatDay(startDate) },
  {
    id: 'return',
    header: 'Return',
    numeric: true,
    cell: ({ returnPercent }) => <ReturnValue percent={returnPercent} />,
  },
];

export function RollingReturnsCard({ schemeCode }: { schemeCode: string }) {
  const [window, setWindow] = useState<RollingWindow>('1Y');
  const { data, error, refetch } = useRollingReturns(schemeCode, window);
  return (
    <Card>
      <CardHeader
        title="Rolling returns"
        description="The return of every period of this length, one ending on each day with a NAV. It shows how much the start date matters."
      />
      <div className="grid grid-cols-1 gap-3.5">
        <div className="flex">
          <ChoiceBar
            label="Length of each period"
            choices={windowChoices}
            value={window}
            onChange={setWindow}
          />
        </div>
        {!data ? (
          error ? (
            <ErrorState error={error} onRetry={() => void refetch()} />
          ) : (
            <LoadingState label="rolling returns" rows={6} />
          )
        ) : data.summary ? (
          <Rolling key={`${schemeCode} ${window}`} rolling={data} window={window} />
        ) : (
          <UnavailableState {...describeUnavailable(data.unavailable ?? 'NOT_ENOUGH_HISTORY')} />
        )}
      </div>
    </Card>
  );
}

function Rolling({ rolling, window }: { rolling: RollingReturns; window: RollingWindow }) {
  const { returns, summary, annualised, skipped, largeChanges, sources } = rolling;
  const [asTable, setAsTable] = useState(false);
  const [page, setPage] = useState(1);
  const [size, setSize] = useState<number>(SIZES[0]);
  const points = useMemo(
    () => returns.map(({ endDate, returnPercent }) => ({ at: endDate, value: returnPercent })),
    [returns],
  );
  const newestFirst = useMemo(() => [...returns].reverse(), [returns]);

  return (
    <>
      <dl className="grid grid-cols-2 gap-3 tablet:grid-cols-4">
        <Figure label="Lowest" percent={summary!.minimum} />
        <Figure label="Median" percent={summary!.median} />
        <Figure label="Highest" percent={summary!.maximum} />
        <div className="rounded-tile bg-chip px-4 py-3">
          <dt className="text-note text-muted">Periods counted</dt>
          <dd className="text-movement font-semibold">{returns.length.toLocaleString('en-IN')}</dd>
        </div>
      </dl>
      <p className="text-note text-muted">
        Periods of {windowNames[window]}
        {annualised ? ', as a return per year' : ''}, ending from {formatDay(returns[0]!.endDate)}{' '}
        to {formatDay(returns.at(-1)!.endDate)}. They overlap, so they are not independent results.
        {skipped > 0 &&
          ` ${skipped.toLocaleString('en-IN')} more could not be calculated, because no NAV is near their start.`}
      </p>
      {largeChanges.length > 0 && (
        <Notice tone="warning" title="The history has an unusually large NAV change">
          {LARGE_CHANGE}
        </Notice>
      )}
      <div className="flex justify-end">
        <Button variant="quiet" onClick={() => setAsTable(!asTable)}>
          {asTable ? 'View rolling returns as chart' : 'View rolling returns as table'}
        </Button>
      </div>
      {asTable ? (
        <>
          <DataTable
            caption="Rolling returns"
            columns={columns}
            rows={newestFirst.slice((page - 1) * size, page * size)}
            rowKey={({ endDate }) => endDate}
          />
          <Pagination
            page={page}
            size={size}
            total={returns.length}
            sizes={SIZES}
            onPageChange={setPage}
            onSizeChange={(next) => {
              setSize(next);
              setPage(1);
            }}
          />
        </>
      ) : (
        <LineChart
          label="Rolling returns by end date. Use the arrow keys to move between days."
          points={points}
          formatValue={formatPercent}
          formatNumber={(value) => `${value.toFixed(1)}%`}
          unit={annualised ? 'Percent per year, by end date' : 'Percent, by end date'}
          zeroLine
        />
      )}
      <p className="text-note text-muted">{sources.join('. ')}</p>
    </>
  );
}

function Figure({ label, percent }: { label: string; percent: string }) {
  return (
    <div className="rounded-tile bg-chip px-4 py-3">
      <dt className="text-note text-muted">{label}</dt>
      <dd className="text-movement">
        <ReturnValue percent={percent} />
      </dd>
    </div>
  );
}
