import { useState, type ReactNode } from 'react';
import { Button } from '@/components/Button';
import { DataTable, type Column, type TableSort } from '@/components/DataTable';
import { PointsValue, ReturnValue } from '@/components/ReturnValue';
import {
  formatIstTime,
  formatPercent,
  formatPoints,
  formatRupees,
  formatWeight,
} from '@/lib/format';
import { sortRows } from '@/lib/sort-rows';
import type { ContributionParts, MissingShare, ShareContribution } from './contribution-data';
import { problemTexts } from './describe-estimate';
import { Est } from './IndicativeNavValue';

const SHOWN = 10;

type Share = ShareContribution | MissingShare;

const share: Column<Share> = {
  id: 'name',
  header: 'Share',
  sortable: true,
  cell: ({ name, isin, symbol }) => (
    <>
      <span className="break-words">{name ?? 'Name not disclosed'}</span>
      {(symbol ?? isin) && <Detail>{[symbol, isin].filter(Boolean).join(', ')}</Detail>}
    </>
  ),
};

const disclosed: Column<Share> = {
  id: 'disclosed',
  header: 'Disclosed weight',
  numeric: true,
  sortable: true,
  cell: ({ disclosedPercent }) => disclosedPercent && formatWeight(disclosedPercent),
};

const price: Column<Share> = {
  id: 'price',
  header: 'Price',
  numeric: true,
  cell: ({ price: value, priceAt }) =>
    value && (
      <>
        {formatRupees(value)}
        {priceAt && <Detail>at {formatIstTime(priceAt)}</Detail>}
      </>
    ),
};

const columns: Column<ShareContribution>[] = [
  share,
  disclosed,
  {
    id: 'weight',
    header: 'Weight used',
    numeric: true,
    sortable: true,
    cell: ({ weightPercent }) => formatWeight(weightPercent),
  },
  price,
  {
    id: 'change',
    header: 'Price change',
    numeric: true,
    sortable: true,
    cell: ({ changePercent, previousClose }) => (
      <>
        <ReturnValue percent={changePercent} />
        <Detail>from {formatRupees(previousClose)}</Detail>
      </>
    ),
  },
  {
    id: 'contribution',
    header: 'Contribution, points',
    numeric: true,
    sortable: true,
    cell: ({ contributionPercent }) => (
      <>
        <PointsValue points={contributionPercent} /> <Est />
      </>
    ),
  },
];

const sortValues: Record<string, (row: ShareContribution) => string | number | null> = {
  name: ({ name }) => name,
  disclosed: ({ disclosedPercent }) => disclosedPercent && Number(disclosedPercent),
  weight: ({ weightPercent }) => Number(weightPercent),
  change: ({ changePercent }) => Number(changePercent),
  contribution: ({ contributionPercent }) => Number(contributionPercent),
};

const missingColumns: Column<MissingShare>[] = [
  { ...share, sortable: false },
  { ...disclosed, sortable: false },
  {
    id: 'problem',
    header: 'Why it was not used',
    cell: ({ problem }) => problemTexts[problem],
  },
  { ...price, header: 'Price received' },
];

const key = ({ id }: Share) => String(id);

/** Every share with a usable price, with the figures that its contribution is calculated from. */
export function ContributionTable({ shares }: { shares: readonly ShareContribution[] }) {
  const [showsAll, setShowsAll] = useState(false);
  const [sort, setSort] = useState<TableSort>({
    columnId: 'contribution',
    direction: 'descending',
  });
  const rows = sortRows(shares, sortValues[sort.columnId]!, sort.direction);
  return (
    <TableSection
      title="Shares with a usable price"
      text="Contribution is the weight used times the price change. The weight used is the disclosed weight, adjusted where possible for price changes up to the previous close. Figures are rounded, so adding them by hand can differ slightly from the total."
    >
      <DataTable
        caption="Shares with a usable price"
        columns={columns}
        rows={showsAll ? rows : rows.slice(0, SHOWN)}
        rowKey={key}
        sort={sort}
        onSortChange={setSort}
      />
      {rows.length > SHOWN && (
        <Button
          variant="quiet"
          className="justify-self-start"
          aria-expanded={showsAll}
          onClick={() => setShowsAll(!showsAll)}
        >
          {showsAll ? `Show the first ${SHOWN}` : `Show all ${rows.length}`}
        </Button>
      )}
    </TableSection>
  );
}

/** @param parts null when the estimate is withheld, so that nothing is assumed */
export function MissingShares({
  shares,
  parts,
}: {
  shares: readonly MissingShare[];
  parts: ContributionParts | null;
}) {
  const withoutWeight = shares.filter(({ problem }) => problem === 'NO_WEIGHT').length;
  return (
    <TableSection
      title="Shares without a usable price"
      text={[
        'They are never treated as unchanged.',
        parts &&
          Number(parts.missingWeightPercent) !== 0 &&
          `The estimate assumes that they moved ${formatPercent(parts.assumedChangePercent)}, the average of the shares with a price. With ${formatWeight(parts.missingWeightPercent)} of the fund, that adds ${formatPoints(parts.assumedPercent)} points.`,
        withoutWeight > 0 &&
          `${withoutWeight === 1 ? '1 share has' : `${withoutWeight} shares have`} no disclosed weight, so the coverage does not include ${withoutWeight === 1 ? 'it' : 'them'}.`,
      ]
        .filter(Boolean)
        .join(' ')}
    >
      <DataTable
        caption="Shares without a usable price"
        columns={missingColumns}
        rows={shares}
        rowKey={key}
      />
    </TableSection>
  );
}

function TableSection({
  title,
  text,
  children,
}: {
  title: string;
  text: string;
  children: ReactNode;
}) {
  return (
    <section className="grid grid-cols-1 gap-3">
      <div>
        <h2 className="font-serif text-title font-semibold tracking-tight">{title}</h2>
        <p className="max-w-[92ch] text-note text-muted">{text}</p>
      </div>
      {children}
    </section>
  );
}

function Detail({ children }: { children: ReactNode }) {
  return <span className="block text-note font-normal text-muted">{children}</span>;
}
