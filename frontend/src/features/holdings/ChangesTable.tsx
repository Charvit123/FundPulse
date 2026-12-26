import clsx from 'clsx';
import { useState } from 'react';
import { DataTable, type Column, type TableSort } from '@/components/DataTable';
import { Pagination } from '@/components/Pagination';
import { formatQuantity } from '@/lib/format';
import { describeEvent } from '@/lib/security-event';
import { sortRows } from '@/lib/sort-rows';
import { CHANGES, type Change, type HoldingChange } from './changes-data';
import { changeNames, longestChange, quantityNames, type Days } from './describe-changes';
import { describeAssetClass } from './describe-holdings';
import { weightColumns } from './weight-columns';

const SIZES = [25, 50, 100] as const;

interface ChangesTableProps {
  holdings: readonly HoldingChange[];
  counts: ReadonlyMap<Change, number>;
  days: Days;
}

/** Every security of the two portfolios. The counts above the table are also its filter. */
export function ChangesTable({ holdings, counts, days }: ChangesTableProps) {
  const [only, setOnly] = useState<Change | null>(null);
  // The API sends the largest changes first, whether a security is new, gone or has another weight.
  const [sort, setSort] = useState<TableSort>();
  const [page, setPage] = useState(1);
  const [size, setSize] = useState<number>(SIZES[0]);
  const shown = only ? holdings.filter(({ change }) => change === only) : holdings;
  const rows = sort ? sortRows(shown, sortValues[sort.columnId]!, sort.direction) : shown;

  return (
    <section className="grid grid-cols-1 gap-3">
      <div>
        <h2 className="font-serif text-title font-semibold tracking-tight">Securities</h2>
        <p className="max-w-[92ch] text-note text-muted">
          Followed by ISIN, in percent of net assets. Differences below 0.01 points count as the
          same weight. Choose a number to see only those.
        </p>
      </div>
      <div
        role="group"
        aria-label="Kind of change"
        className="grid grid-cols-2 gap-2.5 tablet:grid-cols-3 desktop:grid-cols-6"
      >
        {CHANGES.map((change) => {
          const number = counts.get(change) ?? 0;
          return (
            <button
              key={change}
              type="button"
              aria-pressed={only === change}
              disabled={number === 0}
              onClick={() => {
                setOnly(only === change ? null : change);
                setPage(1);
              }}
              className={clsx(
                'rounded-tile border-[1.5px] bg-card px-4 py-3 text-left transition-colors',
                only === change ? 'border-action' : 'border-line',
                number > 0 && 'hover:bg-chip/60',
              )}
            >
              <span className="block font-serif text-metric font-semibold">{number}</span>
              <span className="text-note text-muted">{changeNames[change]}</span>
            </button>
          );
        })}
      </div>
      {holdings.length === 0 ? (
        <p className="text-muted">Neither portfolio has a security with a valid ISIN.</p>
      ) : (
        <DataTable
          caption="Changes by security"
          columns={columnsFor(days, longestChange(holdings))}
          rows={rows.slice((page - 1) * size, page * size)}
          rowKey={({ isin }) => isin}
          sort={sort}
          onSortChange={(next) => {
            setSort(next);
            setPage(1);
          }}
        />
      )}
      {rows.length > SIZES[0] && (
        <Pagination
          page={page}
          size={size}
          total={rows.length}
          sizes={SIZES}
          onPageChange={setPage}
          onSizeChange={(next) => {
            setSize(next);
            setPage(1);
          }}
        />
      )}
      <p className="text-note text-muted">
        Quantities are as disclosed and not adjusted for splits or bonus issues, which change the
        number of shares without a trade.
      </p>
    </section>
  );
}

/** Numbers here only decide the order. */
const amount = (percent: string | null) => (percent === null ? null : Number(percent));

const sortValues: Record<string, (row: HoldingChange) => string | number | null> = {
  name: ({ name }) => name,
  change: ({ change }) => changeNames[change],
  earlier: ({ earlierPercent }) => amount(earlierPercent),
  later: ({ laterPercent }) => amount(laterPercent),
  points: ({ points }) => amount(points),
};

function columnsFor(days: Days, longest: number): Column<HoldingChange>[] {
  return [
    { id: 'name', header: 'Security', sortable: true, cell: SecurityCell },
    {
      id: 'change',
      header: 'Change',
      sortable: true,
      cell: ({ change }) => changeNames[change],
    },
    ...weightColumns(days, longest, true),
    { id: 'quantity', header: 'Quantity', numeric: true, cell: QuantityCell },
  ];
}

function SecurityCell(row: HoldingChange) {
  const { name, isin, earlierName, assetClass, industry, events, possiblySameAs, change } = row;
  const notes = [
    earlierName && `Named “${earlierName}” in the earlier file`,
    ...events.map(describeEvent),
    possiblySameAs &&
      `Possibly the same company as ${possiblySameAs}, which is ${change === 'NEW' ? 'no longer listed' : 'new'}. No source confirms it.`,
  ].filter(Boolean);
  return (
    <>
      <span className="break-words">{name ?? 'Name not disclosed'}</span>
      <span className="block text-note font-normal text-muted">
        {isin}, {industry ?? describeAssetClass(assetClass)}
      </span>
      {notes.map((note) => (
        <span
          key={note as string}
          className="block max-w-[44ch] text-note font-normal text-warning"
        >
          {note}
        </span>
      ))}
    </>
  );
}

function QuantityCell({ earlierQuantity, laterQuantity, quantityChange }: HoldingChange) {
  if (!earlierQuantity || !laterQuantity) {
    const only = laterQuantity ?? earlierQuantity;
    return only && formatQuantity(only);
  }
  return (
    <>
      <span className="font-semibold">
        {quantityChange ? quantityNames[quantityChange] : 'Not comparable'}
      </span>
      <span className="block text-note text-muted">
        {formatQuantity(earlierQuantity)} to {formatQuantity(laterQuantity)}
      </span>
    </>
  );
}
