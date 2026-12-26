import { useState, type CSSProperties } from 'react';
import { Button } from '@/components/Button';
import { DataTable, type Column, type TableSort } from '@/components/DataTable';
import type { Placed } from '@/features/comparison/describe-comparison';
import { formatWeight } from '@/lib/format';
import { describeEvent } from '@/lib/security-event';
import { sortRows } from '@/lib/sort-rows';
import type { OverlapFund, SharedStock } from './overlap-data';

const SHOWN = 15;

interface SharedStocksCardProps {
  funds: readonly Placed<OverlapFund>[];
  stocks: readonly SharedStock[];
}

/** A heatmap that is also a table: every shared stock with its weight in each fund. A darker shade is a larger weight. */
export function SharedStocksCard({ funds, stocks }: SharedStocksCardProps) {
  const [showsAll, setShowsAll] = useState(false);
  const [sort, setSort] = useState<TableSort>({ columnId: 'heldBy', direction: 'descending' });
  const disclosed = funds.filter(({ portfolio }) => typeof portfolio !== 'string');
  if (disclosed.length < 2) return null;

  const strongest = Math.max(
    0,
    ...stocks.flatMap(({ weights }) => [...weights.values()].map((weight) => Number(weight ?? 0))),
  );
  const columns: Column<SharedStock>[] = [
    {
      id: 'name',
      header: 'Share',
      sortable: true,
      cell: ({ name, isin, events }) => (
        <>
          <span className="break-words">{name ?? 'Name not disclosed'}</span>
          <span className="block text-note font-normal text-muted">{isin}</span>
          {events.map((event) => (
            <span
              key={`${event.isin} ${event.kind}`}
              className="block text-note font-normal text-muted"
            >
              {describeEvent(event)}
            </span>
          ))}
        </>
      ),
    },
    {
      id: 'heldBy',
      header: 'Held by',
      numeric: true,
      sortable: true,
      cell: ({ heldBy }) => `${heldBy} of ${disclosed.length}`,
    },
    ...disclosed.map(({ schemeCode, shortName }): Column<SharedStock> => ({
      id: schemeCode,
      header: shortName,
      numeric: true,
      sortable: true,
      cell: ({ weights }) => <HeatCell weight={weights.get(schemeCode)} strongest={strongest} />,
    })),
  ];
  const sortValue = (stock: SharedStock): string | number | null => {
    if (sort.columnId === 'name') return stock.name;
    if (sort.columnId === 'heldBy') return stock.heldBy;
    const weight = stock.weights.get(sort.columnId);
    return weight ? Number(weight) : null;
  };
  const sorted = sortRows(stocks, sortValue, sort.direction);

  return (
    <section className="grid grid-cols-1 gap-3">
      <div className="flex flex-wrap items-end justify-between gap-x-6 gap-y-2">
        <div>
          <h2 className="font-serif text-title font-semibold tracking-tight">Shared stocks</h2>
          <p className="max-w-[80ch] text-note text-muted">
            Every Indian share that at least two of these funds disclosed, in percent of net assets
            on the day of each portfolio.
          </p>
        </div>
        {stocks.length > 0 && (
          <p className="flex items-center gap-2 text-note text-muted">
            0%
            <span className="heat-scale h-3 w-28 rounded-full border border-line" aria-hidden />
            {formatWeight(strongest.toFixed(4))}
          </p>
        )}
      </div>
      {stocks.length === 0 ? (
        <p className="text-muted">These portfolios have no shares in common.</p>
      ) : (
        <DataTable
          caption="Weight of each shared stock by fund"
          columns={columns}
          rows={showsAll ? sorted : sorted.slice(0, SHOWN)}
          rowKey={({ isin }) => isin}
          sort={sort}
          onSortChange={setSort}
        />
      )}
      {stocks.length > SHOWN && (
        <Button
          variant="quiet"
          className="justify-self-start"
          onClick={() => setShowsAll(!showsAll)}
        >
          {showsAll ? `Show the first ${SHOWN}` : `Show all ${stocks.length}`}
        </Button>
      )}
    </section>
  );
}

/** @param weight undefined when the share is not held, and null when its weight is not known */
function HeatCell({ weight, strongest }: { weight?: string | null; strongest: number }) {
  if (weight === undefined) return <span className="text-note text-muted">Not held</span>;
  if (weight === null) return <span className="text-note text-muted">Held, weight not given</span>;
  const heat = strongest > 0 ? Number(weight) / strongest : 0;
  return (
    <span
      className="heat inline-block w-full max-w-40 rounded-item px-3 py-1.5 text-right font-semibold"
      style={{ '--heat': heat.toFixed(3) } as CSSProperties}
    >
      {formatWeight(weight)}
    </span>
  );
}
