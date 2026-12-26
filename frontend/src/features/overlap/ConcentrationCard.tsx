import type { ReactNode } from 'react';
import { Link } from 'react-router';
import { Badge } from '@/components/Badge';
import { DataTable, type Column } from '@/components/DataTable';
import { ColorMark } from '@/features/comparison/ColorMark';
import { portfolioReasons, type Placed } from '@/features/comparison/describe-comparison';
import { WeightBar } from '@/features/comparison/PortfolioCards';
import { fundPath } from '@/features/funds/describe-fund';
import { formatDay, formatWeight } from '@/lib/format';
import type { OverlapFund, OverlapPortfolio } from './overlap-data';

type Fund = Placed<OverlapFund>;

/** How much of each portfolio is in its largest positions, with the day of the portfolio. */
export function ConcentrationCard({ funds }: { funds: readonly Fund[] }) {
  const weight = (
    id: string,
    header: string,
    percentOf: (portfolio: OverlapPortfolio) => string | null,
  ): Column<Fund> => ({
    id,
    header,
    numeric: true,
    cell: withPortfolio((portfolio, slot) => {
      const percent = percentOf(portfolio);
      return percent ? (
        <>
          <span className="font-semibold">{formatWeight(percent)}</span>
          <WeightBar percent={percent} longest={100} slot={slot} />
        </>
      ) : (
        'No weights disclosed'
      );
    }),
  });
  const columns: Column<Fund>[] = [
    {
      id: 'fund',
      header: 'Fund',
      cell: ({ schemeCode, shortName, slot, categoryName, ended }) => (
        <>
          <Link to={fundPath(schemeCode)} className="flex items-center gap-2.5 hover:underline">
            <ColorMark slot={slot} />
            <span className="min-w-0 break-words">{shortName}</span>
          </Link>
          <span className="block text-note font-normal text-muted">
            {[categoryName ?? 'Category not stated', ended && 'Closed or merged']
              .filter(Boolean)
              .join('. ')}
          </span>
        </>
      ),
    },
    {
      id: 'date',
      header: 'Portfolio of',
      cell: withPortfolio(({ asOfDate, ageDays, overdue }) => (
        <>
          <span className="whitespace-nowrap">{formatDay(asOfDate)}</span>
          <span className="block text-note text-muted">
            {ageDays === 1 ? '1 day old' : `${ageDays} days old`}
          </span>
          {overdue && <Badge tone="warning">Newer one is due</Badge>}
        </>
      )),
    },
    {
      id: 'securities',
      header: 'Securities',
      numeric: true,
      cell: withPortfolio(({ securities, holdingsWithoutWeight }) => (
        <>
          {securities}
          {holdingsWithoutWeight > 0 && (
            <span className="block text-note text-muted">
              {holdingsWithoutWeight === 1 ? '1 line has' : `${holdingsWithoutWeight} lines have`}{' '}
              no weight
            </span>
          )}
        </>
      )),
    },
    weight('largest', 'Largest holding', ({ largestPercent }) => largestPercent),
    weight('five', '5 largest', ({ topFivePercent }) => topFivePercent),
    weight('ten', '10 largest', ({ topTenPercent }) => topTenPercent),
    {
      id: 'sector',
      header: 'Largest sector',
      numeric: true,
      cell: withPortfolio(({ industries }) => {
        const largest = industries.find(({ name }) => name !== null);
        return largest ? (
          <>
            <span className="font-semibold">{formatWeight(largest.weightPercent)}</span>
            <span className="block text-note break-words text-muted">{largest.name}</span>
          </>
        ) : (
          'No sectors named'
        );
      }),
    },
  ];
  return (
    <section className="grid grid-cols-1 gap-3">
      <div>
        <h2 className="font-serif text-title font-semibold tracking-tight">Concentration</h2>
        <p className="max-w-[92ch] text-note text-muted">
          How much of each portfolio is in its largest positions. Bars go up to 100%. Cash and
          derivatives are not positions.
        </p>
      </div>
      <DataTable
        caption="Concentration of each fund"
        columns={columns}
        rows={funds}
        rowKey={({ schemeCode }) => schemeCode}
      />
    </section>
  );
}

function withPortfolio(cell: (portfolio: OverlapPortfolio, slot: number) => ReactNode) {
  return function PortfolioCell({ portfolio, slot }: Fund) {
    return typeof portfolio === 'string' ? (
      <span className="text-note text-muted">{portfolioReasons[portfolio]}</span>
    ) : (
      cell(portfolio, slot)
    );
  };
}
