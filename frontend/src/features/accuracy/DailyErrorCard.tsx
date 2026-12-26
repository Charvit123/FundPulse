import { useMemo, useState } from 'react';
import { Button } from '@/components/Button';
import { Card, CardHeader } from '@/components/Card';
import { MultiLineChart, type NamedLine } from '@/components/chart/MultiLineChart';
import { DataTable, type Column } from '@/components/DataTable';
import { Pagination } from '@/components/Pagination';
import { formatDay, formatWeight } from '@/lib/format';
import type { DayError } from './accuracy-data';

const PAGE_SIZES = [25, 50, 100] as const;

interface DailyErrorCardProps {
  /** Oldest first. Keep the same array while nothing changes. */
  days: readonly DayError[];
  ofOneFund: boolean;
}

/** The size of the error on every day that could be compared, beside the error of "no change". */
export function DailyErrorCard({ days, ofOneFund }: DailyErrorCardProps) {
  const [asTable, setAsTable] = useState(false);
  const lines = useMemo<NamedLine[]>(
    () => [
      {
        id: 'no-change',
        name: 'If we had said “no change”',
        colorToken: '--fp-series-2',
        points: days.map(({ date, noChangeError }) => ({ at: date, value: noChangeError })),
      },
      {
        id: 'estimate',
        name: 'Error of the estimate',
        colorToken: '--fp-series-1',
        points: days.map(({ date, error }) => ({ at: date, value: error })),
      },
    ],
    [days],
  );
  if (days.length === 0) return null;
  return (
    <Card>
      <CardHeader
        title="Error on each day"
        description={`Percent of the official NAV, without direction. ${
          ofOneFund ? '' : 'The median of the funds on each day. '
        }Days that were left out are not drawn.`}
        aside={
          <Button variant="quiet" onClick={() => setAsTable(!asTable)}>
            {asTable ? 'View as chart' : 'View as table'}
          </Button>
        }
      />
      {asTable ? (
        <ErrorTable days={days} />
      ) : (
        <MultiLineChart
          label="Error on each day. Use the arrow keys to move between days."
          lines={lines}
          formatValue={formatWeight}
          formatNumber={(value) => `${value.toFixed(2)}%`}
        />
      )}
    </Card>
  );
}

const columns: Column<DayError>[] = [
  { id: 'date', header: 'Day', cell: ({ date }) => formatDay(date) },
  {
    id: 'error',
    header: 'Error of the estimate',
    numeric: true,
    cell: ({ error }) => formatWeight(error),
  },
  {
    id: 'noChange',
    header: 'If we had said “no change”',
    numeric: true,
    cell: ({ noChangeError }) => formatWeight(noChangeError),
  },
];

function ErrorTable({ days }: { days: readonly DayError[] }) {
  const [page, setPage] = useState(1);
  const [size, setSize] = useState<number>(PAGE_SIZES[0]);
  // The days can become fewer while the table is open.
  const shown = Math.min(page, Math.ceil(days.length / size));
  return (
    <div className="grid grid-cols-1 gap-3.5">
      <DataTable
        caption="Error on each day"
        columns={columns}
        rows={days.toReversed().slice((shown - 1) * size, shown * size)}
        rowKey={({ date }) => date}
      />
      <Pagination
        page={shown}
        size={size}
        total={days.length}
        sizes={PAGE_SIZES}
        onPageChange={setPage}
        onSizeChange={(next) => {
          setSize(next);
          setPage(1);
        }}
      />
    </div>
  );
}
