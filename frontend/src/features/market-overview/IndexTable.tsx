import { DataTable, type Column } from '@/components/DataTable';
import { ReturnValue } from '@/components/ReturnValue';
import { formatDay, formatRatio } from '@/lib/format';
import type { IndexLevel } from './overview-data';

/** Closing levels of the benchmarks that funds name. There are no levels from during the day. */
export function IndexTable({ indices }: { indices: readonly IndexLevel[] }) {
  return (
    <DataTable
      caption="Closing levels of market indices"
      columns={columns}
      rows={indices}
      rowKey={({ name }) => name}
    />
  );
}

const columns: Column<IndexLevel>[] = [
  { id: 'name', header: 'Total return index', cell: ({ name }) => name },
  { id: 'level', header: 'Closing level', numeric: true, cell: ({ level }) => formatRatio(level) },
  { id: 'date', header: 'Date', cell: ({ date }) => formatDay(date) },
  {
    id: 'change',
    header: 'Change from the close before',
    numeric: true,
    cell: ({ changePercent, previousDate }) =>
      changePercent &&
      previousDate && (
        <>
          <ReturnValue percent={changePercent} />
          <span className="block text-note text-muted">since {formatDay(previousDate)}</span>
        </>
      ),
  },
];
