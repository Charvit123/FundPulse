import clsx from 'clsx';
import { useState } from 'react';
import { Card, CardHeader } from '@/components/Card';
import { DataTable, type Column } from '@/components/DataTable';
import { formatWeight } from '@/lib/format';
import { ColorMark } from './ColorMark';
import type { CommonStock, PairOverlap } from './comparison-data';
import type { PlacedFund } from './describe-comparison';

interface Pair extends PairOverlap {
  key: string;
  one: PlacedFund;
  other: PlacedFund;
}

interface OverlapCardProps {
  funds: readonly PlacedFund[];
  overlaps: readonly PairOverlap[];
}

/** How much of each pair of portfolios is in the same shares, and which shares those are. */
export function OverlapCard({ funds, overlaps }: OverlapCardProps) {
  const [chosen, setChosen] = useState<string | null>(null);
  const byCode = new Map(funds.map((fund) => [fund.schemeCode, fund]));
  const pairs = overlaps
    .flatMap((overlap): Pair[] => {
      const one = byCode.get(overlap.first);
      const other = byCode.get(overlap.second);
      return one && other
        ? [{ ...overlap, key: `${overlap.first} ${overlap.second}`, one, other }]
        : [];
    })
    .sort((a, b) => Number(b.percent ?? -1) - Number(a.percent ?? -1));
  const selected = pairs.find(({ key }) => key === chosen) ?? pairs[0];
  if (!selected) return null;
  const unmatched = funds.filter(
    ({ portfolio }) =>
      typeof portfolio !== 'string' && Number(portfolio.equityWithoutIsinPercent) > 0,
  );

  return (
    <Card>
      <CardHeader
        title="Stock overlap"
        description="For each Indian share that both funds hold, the smaller of its two weights, added up. Cash, debt and foreign shares do not count."
      />
      <div className="grid grid-cols-1 items-start gap-x-9 gap-y-6 desktop:grid-cols-2">
        <ul className="grid gap-2" aria-label="Pairs of funds">
          {pairs.map((pair) => (
            <li key={pair.key}>
              <PairButton
                pair={pair}
                isSelected={pair === selected}
                onSelect={() => setChosen(pair.key)}
              />
            </li>
          ))}
        </ul>
        <CommonStocks key={selected.key} pair={selected} />
      </div>
      {unmatched.length > 0 && (
        <p className="mt-4 text-note text-muted">
          Some shares have no valid ISIN in the file and cannot be matched, so the true overlap can
          be higher:{' '}
          {unmatched
            .map(({ shortName, portfolio }) =>
              typeof portfolio === 'string'
                ? ''
                : `${shortName} ${formatWeight(portfolio.equityWithoutIsinPercent)}`,
            )
            .join(', ')}
          .
        </p>
      )}
    </Card>
  );
}

interface PairButtonProps {
  pair: Pair;
  isSelected: boolean;
  onSelect: () => void;
}

function PairButton({ pair, isSelected, onSelect }: PairButtonProps) {
  const { one, other, percent } = pair;
  return (
    <button
      type="button"
      aria-pressed={isSelected}
      onClick={onSelect}
      className={clsx(
        'w-full rounded-tile border-[1.5px] p-3.5 text-left transition-colors',
        isSelected ? 'border-action bg-chip/60' : 'border-line hover:bg-chip/60',
      )}
    >
      <span className="flex items-start justify-between gap-3">
        <span className="grid min-w-0 gap-1">
          {[one, other].map(({ schemeCode, slot, shortName }, index) => (
            <span key={schemeCode} className="flex items-center gap-2.5">
              <ColorMark slot={slot} />
              <span className="min-w-0 break-words">
                {index === 1 && <span className="sr-only">and </span>}
                {shortName}
              </span>
            </span>
          ))}
        </span>
        <span className={percent ? 'text-title font-semibold' : 'text-note text-muted'}>
          {percent ? formatWeight(percent) : 'Not available'}
        </span>
      </span>
      {/* From 0 to 100%, so that the bars show the share itself. */}
      <span className="mt-2.5 block h-2 rounded-full bg-track" aria-hidden>
        <span
          className="weight-bar block h-full rounded-full bg-action"
          style={{ width: `${Math.min(100, Number(percent ?? 0))}%` }}
        />
      </span>
    </button>
  );
}

function CommonStocks({ pair }: { pair: Pair }) {
  const { one, other, unavailable, sameFund, commonStocks, commonStocksWithoutWeight, largest } =
    pair;
  if (unavailable) {
    return (
      <p className="text-muted">
        {unavailable === 'NO_PORTFOLIO'
          ? 'At least one of these funds has no portfolio that FundPulse can use.'
          : 'At least one of these portfolios has no Indian shares that can be matched.'}
      </p>
    );
  }
  const columns: Column<CommonStock>[] = [
    { id: 'name', header: 'Share', cell: ({ name, isin }) => name ?? isin },
    {
      id: 'first',
      header: one.shortName,
      numeric: true,
      cell: ({ firstPercent }) => formatWeight(firstPercent),
    },
    {
      id: 'second',
      header: other.shortName,
      numeric: true,
      cell: ({ secondPercent }) => formatWeight(secondPercent),
    },
  ];
  return (
    <div className="grid grid-cols-1 gap-2.5">
      <p>
        <span className="font-semibold">
          {commonStocks === 0
            ? 'No shares in common'
            : commonStocks === 1
              ? '1 share in common'
              : `${commonStocks} shares in common`}
        </span>
        {commonStocks > largest.length && `. The ${largest.length} with the largest overlap:`}
      </p>
      {sameFund && (
        <p className="text-note text-muted">
          These are plans of one fund, so they have the same portfolio.
        </p>
      )}
      {commonStocksWithoutWeight > 0 && (
        <p className="text-note text-muted">
          {commonStocksWithoutWeight} more in common without a disclosed weight, not in the
          percentage.
        </p>
      )}
      {largest.length > 0 && (
        <DataTable
          caption="Shares that both funds hold"
          columns={columns}
          rows={largest}
          rowKey={({ isin }) => isin}
        />
      )}
    </div>
  );
}
