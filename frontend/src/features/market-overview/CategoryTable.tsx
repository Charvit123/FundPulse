import { useState } from 'react';
import { DataTable, type Column, type TableSort } from '@/components/DataTable';
import { ReturnValue } from '@/components/ReturnValue';
import { periodLabels } from '@/features/performance/describe-performance';
import { sortRows } from '@/lib/sort-rows';
import { CATEGORY_PERIODS, type CategoryPeriod, type CategoryReturns } from './overview-data';

const resultOf = (row: CategoryReturns, period: CategoryPeriod) =>
  row.periods.find((item) => item.period === period);

/** Median returns of every category and period, from official NAVs only. */
export function CategoryTable({ categories }: { categories: readonly CategoryReturns[] }) {
  const [sort, setSort] = useState<TableSort>({ columnId: 'name', direction: 'ascending' });
  const rows = sortRows(
    categories,
    (row) => {
      const period = CATEGORY_PERIODS.find((item) => item === sort.columnId);
      if (!period) return sort.columnId === 'funds' ? row.funds : row.name;
      const percent = resultOf(row, period)?.medianPercent;
      return percent ? Number(percent) : null;
    },
    sort.direction,
  );
  return (
    <DataTable
      caption="Median return by category"
      columns={columns}
      rows={rows}
      rowKey={({ code }) => code}
      sort={sort}
      onSortChange={setSort}
    />
  );
}

const columns: Column<CategoryReturns>[] = [
  {
    id: 'name',
    header: 'Category',
    sortable: true,
    cell: ({ name, group }) => (
      <>
        {name}
        {group && <span className="block text-note font-medium text-muted">{group}</span>}
      </>
    ),
  },
  { id: 'funds', header: 'Funds', numeric: true, sortable: true, cell: ({ funds }) => funds },
  ...CATEGORY_PERIODS.map((period): Column<CategoryReturns> => ({
    id: period,
    header: periodLabels[period],
    numeric: true,
    sortable: true,
    cell: (row) => {
      const result = resultOf(row, period);
      if (!result?.medianPercent) return <span className="text-muted">None</span>;
      return (
        <>
          <ReturnValue percent={result.medianPercent} />
          {result.funds < row.funds && (
            <span className="block text-note whitespace-nowrap text-muted">
              {result.funds} of {row.funds}
            </span>
          )}
          {result.fundsWithLargeNavChange > 0 && (
            <span className="block text-note whitespace-nowrap text-warning">
              {result.fundsWithLargeNavChange} to check
            </span>
          )}
        </>
      );
    },
  })),
];
