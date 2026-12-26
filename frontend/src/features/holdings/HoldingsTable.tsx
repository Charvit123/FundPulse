import { useState } from 'react';
import { DataTable, type Column, type TableSort } from '@/components/DataTable';
import { Pagination } from '@/components/Pagination';
import { formatCrore, formatQuantity, formatWeight } from '@/lib/format';
import { sortRows } from '@/lib/sort-rows';
import { describeAssetClass, describeMatch } from './describe-holdings';
import type { Holding } from './holdings-data';

const SIZES = [25, 50, 100] as const;

const columns: Column<Holding>[] = [
  {
    id: 'name',
    header: 'Instrument',
    sortable: true,
    cell: ({ name, isin, statedIsin }) => (
      <>
        <span className="break-words">{name ?? 'Name not disclosed'}</span>
        {(isin ?? statedIsin) && (
          <span className="block text-note font-normal text-muted">
            {isin ?? `${statedIsin} (not a valid ISIN)`}
          </span>
        )}
      </>
    ),
  },
  {
    id: 'type',
    header: 'Type',
    sortable: true,
    cell: ({ assetClass }) => describeAssetClass(assetClass),
  },
  {
    id: 'industry',
    header: 'Industry or rating',
    cell: ({ industry, rating }) => industry ?? rating,
  },
  {
    id: 'weight',
    header: 'Weight',
    numeric: true,
    sortable: true,
    cell: ({ weightPercent, weightText }) =>
      weightPercent ? formatWeight(weightPercent) : weightText && `Shown as “${weightText}”`,
  },
  {
    id: 'quantity',
    header: 'Quantity',
    numeric: true,
    cell: ({ quantity }) => quantity && formatQuantity(quantity),
  },
  {
    id: 'value',
    header: 'Value (₹ crore)',
    numeric: true,
    sortable: true,
    cell: ({ marketValue }) => marketValue && formatCrore(marketValue),
  },
  { id: 'match', header: 'Listed stock', cell: describeMatch },
];

/** Numbers here only decide the order. The amounts on the page come from the text. */
const amount = (value: string | null) => (value === null ? null : Number(value));

const sortValues: Record<string, (holding: Holding) => string | number | null> = {
  name: ({ name }) => name,
  type: ({ assetClass }) => assetClass && describeAssetClass(assetClass),
  weight: ({ weightPercent }) => amount(weightPercent),
  value: ({ marketValue }) => amount(marketValue),
};

/** Every line of one portfolio. The API sends all of them, so sorting and paging need no request. */
export function HoldingsTable({ holdings }: { holdings: readonly Holding[] }) {
  const [sort, setSort] = useState<TableSort>({ columnId: 'weight', direction: 'descending' });
  const [page, setPage] = useState(1);
  const [size, setSize] = useState<number>(SIZES[0]);
  const rows = sortRows(holdings, sortValues[sort.columnId]!, sort.direction);

  return (
    <div className="grid grid-cols-1 gap-4.5">
      <DataTable
        caption="Disclosed holdings"
        columns={columns}
        rows={rows.slice((page - 1) * size, page * size)}
        rowKey={({ id }) => String(id)}
        sort={sort}
        onSortChange={(next) => {
          setSort(next);
          setPage(1);
        }}
      />
      {holdings.length > SIZES[0] && (
        <Pagination
          page={page}
          size={size}
          total={holdings.length}
          sizes={SIZES}
          onPageChange={setPage}
          onSizeChange={(next) => {
            setSize(next);
            setPage(1);
          }}
        />
      )}
    </div>
  );
}
