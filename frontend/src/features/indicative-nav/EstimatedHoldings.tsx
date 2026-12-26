import { useState } from 'react';
import { Button } from '@/components/Button';
import { DataTable, type Column } from '@/components/DataTable';
import { ReturnValue } from '@/components/ReturnValue';
import { formatIstTime, formatRupees, formatWeight } from '@/lib/format';
import { sortRows } from '@/lib/sort-rows';
import { problemTexts } from './describe-estimate';
import type { EstimatedHolding } from './estimate-data';
import { Est } from './IndicativeNavValue';

const SHOWN = 10;

const share: Column<EstimatedHolding> = {
  id: 'name',
  header: 'Share',
  cell: ({ name, isin, symbol }) => (
    <>
      <span className="break-words">{name ?? 'Name not disclosed'}</span>
      {(symbol ?? isin) && (
        <span className="block text-note font-normal text-muted">
          {[symbol, isin].filter(Boolean).join(', ')}
        </span>
      )}
    </>
  ),
};

const weight: Column<EstimatedHolding> = {
  id: 'weight',
  header: 'Weight',
  numeric: true,
  cell: ({ weightPercent }) => weightPercent && formatWeight(weightPercent),
};

const price: Column<EstimatedHolding> = {
  id: 'price',
  header: 'Price',
  numeric: true,
  cell: ({ price: value, priceAt }) =>
    value && (
      <>
        {formatRupees(value)}
        {priceAt && <span className="block text-note text-muted">at {formatIstTime(priceAt)}</span>}
      </>
    ),
};

const pricedColumns: Column<EstimatedHolding>[] = [
  share,
  weight,
  price,
  {
    id: 'change',
    header: 'Price change',
    numeric: true,
    cell: ({ changePercent }) => changePercent && <ReturnValue percent={changePercent} />,
  },
  {
    id: 'contribution',
    header: 'Contribution',
    numeric: true,
    cell: ({ contributionPercent }) =>
      contributionPercent && (
        <>
          <ReturnValue percent={contributionPercent} /> <Est />
        </>
      ),
  },
];

const unpricedColumns: Column<EstimatedHolding>[] = [
  share,
  weight,
  {
    id: 'problem',
    header: 'Why it was not used',
    cell: ({ problem }) => problem && problemTexts[problem],
  },
  { ...price, header: 'Price received' },
];

const key = ({ id }: EstimatedHolding) => String(id);

/** The shares behind an estimate, those with the largest effect first, and the shares that could not be used. */
export function EstimatedHoldings({ holdings }: { holdings: readonly EstimatedHolding[] }) {
  const [showsAll, setShowsAll] = useState(false);
  const priced = sortRows(
    holdings.filter(({ problem }) => problem === null),
    ({ contributionPercent }) => Math.abs(Number(contributionPercent)),
    'descending',
  );
  const unpriced = holdings.filter(({ problem }) => problem !== null);

  return (
    <>
      {priced.length > 0 && (
        <section className="grid grid-cols-1 gap-3">
          <div>
            <h2 className="font-serif text-title font-semibold tracking-tight">
              Shares behind the estimate
            </h2>
            <p className="max-w-[92ch] text-note text-muted">
              Largest effect first. Contribution is the weight times the price change, in percentage
              points of the fund. The weights come from the last disclosed portfolio, so the fund
              may hold something else today.
            </p>
          </div>
          <DataTable
            caption="Shares behind the estimate"
            columns={pricedColumns}
            rows={showsAll ? priced : priced.slice(0, SHOWN)}
            rowKey={key}
          />
          {priced.length > SHOWN && (
            <Button
              variant="quiet"
              className="justify-self-start"
              onClick={() => setShowsAll(!showsAll)}
            >
              {showsAll ? `Show the ${SHOWN} largest` : `Show all ${priced.length}`}
            </Button>
          )}
        </section>
      )}
      {unpriced.length > 0 && (
        <section className="grid grid-cols-1 gap-3">
          <div>
            <h2 className="font-serif text-title font-semibold tracking-tight">
              Shares without a usable price
            </h2>
            <p className="max-w-[92ch] text-note text-muted">
              They are not treated as unchanged. An estimate assumes that they moved like the other
              shares.
            </p>
          </div>
          <DataTable
            caption="Shares without a usable price"
            columns={unpricedColumns}
            rows={unpriced}
            rowKey={key}
          />
        </section>
      )}
    </>
  );
}
