import clsx from 'clsx';
import { useState } from 'react';
import { Button } from '@/components/Button';
import { Card, CardHeader } from '@/components/Card';
import { DataTable, type Column } from '@/components/DataTable';
import { formatDay, formatWeight } from '@/lib/format';
import { ColorMark } from './ColorMark';
import type { ComparedPortfolio, Weight } from './comparison-data';
import { barColor, portfolioReasons, type FundMark, type PlacedFund } from './describe-comparison';
import { alignIndustries, type IndustryRow } from './industries';

const INDUSTRIES_SHOWN = 10;

/** A bar below a weight. All bars of a card share one scale. */
export function WeightBar({
  percent,
  longest,
  slot,
}: {
  percent: string;
  longest: number;
  slot: number;
}) {
  const width = longest > 0 ? (Math.max(0, Number(percent)) / longest) * 100 : 0;
  return (
    <span className="mt-1 block h-1.5 rounded-full bg-track" aria-hidden>
      <span
        className={clsx('weight-bar block h-full rounded-full', barColor(slot))}
        style={{ width: `${width}%` }}
      />
    </span>
  );
}

const longestOf = (weights: readonly Weight[]) =>
  Math.max(0, ...weights.map(({ weightPercent }) => Number(weightPercent)));

const portfolioOf = <Portfolio extends object>({
  portfolio,
}: {
  portfolio: Portfolio | string;
}): Portfolio | null => (typeof portfolio === 'string' ? null : portfolio);

/** The ten largest holdings of each fund, side by side. */
export function TopHoldingsCard({ funds }: { funds: readonly PlacedFund[] }) {
  const longest = longestOf(funds.flatMap((fund) => portfolioOf(fund)?.topHoldings ?? []));
  return (
    <Card>
      <CardHeader
        title="Largest disclosed holdings"
        description="Percent of net assets on the day of each portfolio. These are not live positions. Cash and derivatives are left out."
      />
      <div className="grid gap-x-9 gap-y-7 tablet:grid-cols-2 desktop:grid-cols-[repeat(auto-fit,minmax(13rem,1fr))]">
        {funds.map((fund) => {
          const portfolio = portfolioOf(fund);
          return (
            <section key={fund.schemeCode} className="min-w-0">
              <h3 className="flex items-center gap-2.5 font-semibold">
                <ColorMark slot={fund.slot} />
                <span className="min-w-0 break-words">{fund.shortName}</span>
              </h3>
              {portfolio ? (
                <>
                  <p className="mb-3 text-note text-muted">{formatDay(portfolio.asOfDate)}</p>
                  {portfolio.topHoldings.length === 0 && (
                    <p className="text-muted">No holding has a disclosed weight.</p>
                  )}
                  <ol className="grid gap-2.5">
                    {portfolio.topHoldings.map(({ name, weightPercent }, index) => (
                      <li key={index}>
                        <span className="flex items-baseline justify-between gap-3">
                          <span className="min-w-0 break-words">
                            {name ?? 'Name not disclosed'}
                          </span>
                          <span className="font-semibold">{formatWeight(weightPercent)}</span>
                        </span>
                        <WeightBar percent={weightPercent} longest={longest} slot={fund.slot} />
                      </li>
                    ))}
                  </ol>
                </>
              ) : (
                <p className="mt-1 text-muted">
                  {portfolioReasons[fund.portfolio as keyof typeof portfolioReasons]}
                </p>
              )}
            </section>
          );
        })}
      </div>
    </Card>
  );
}

interface IndustryCardProps {
  funds: readonly (FundMark & { portfolio: Pick<ComparedPortfolio, 'industries'> | string })[];
  /** The names come from different fund houses. */
  namesDiffer: boolean;
}

/** Industry weights in rows, so that one industry can be read across funds. */
export function IndustryCard({ funds, namesDiffer }: IndustryCardProps) {
  const [showsAll, setShowsAll] = useState(false);
  const disclosed = funds.filter((fund) => portfolioOf(fund));
  const rows = alignIndustries(disclosed.map((fund) => portfolioOf(fund)!.industries));
  if (rows.length === 0) return null;

  const longest = longestOf(disclosed.flatMap((fund) => portfolioOf(fund)!.industries));
  const columns: Column<IndustryRow>[] = [
    { id: 'industry', header: 'Industry', cell: ({ name }) => name ?? 'Industry not given' },
    ...disclosed.map(({ schemeCode, shortName, slot }, index): Column<IndustryRow> => ({
      id: schemeCode,
      header: shortName,
      numeric: true,
      cell: ({ weights }) => {
        const percent = weights[index];
        return percent ? (
          <>
            {formatWeight(percent)}
            <WeightBar percent={percent} longest={longest} slot={slot} />
          </>
        ) : (
          <span className="text-note text-muted">Not listed</span>
        );
      },
    })),
  ];
  return (
    <section className="grid grid-cols-1 gap-3">
      <div>
        <h2 className="font-serif text-title font-semibold tracking-tight">
          Sectors, as named by the fund houses
        </h2>
        <p className="max-w-[92ch] text-note text-muted">
          Shares only, in percent of net assets on the day of each portfolio.{' '}
          {namesDiffer &&
            'These funds are from different fund houses. Rows are joined when the names are equal, but the same business can have another name in another file, so “Not listed” does not mean zero.'}
        </p>
      </div>
      <DataTable
        caption="Weight of each industry by fund"
        columns={columns}
        rows={showsAll ? rows : rows.slice(0, INDUSTRIES_SHOWN)}
        rowKey={({ key }) => key}
      />
      {rows.length > INDUSTRIES_SHOWN && (
        <Button
          variant="quiet"
          className="justify-self-start"
          onClick={() => setShowsAll(!showsAll)}
        >
          {showsAll ? `Show the ${INDUSTRIES_SHOWN} largest` : `Show all ${rows.length}`}
        </Button>
      )}
    </section>
  );
}
