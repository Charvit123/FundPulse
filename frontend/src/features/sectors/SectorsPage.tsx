import { ChartPie, Layers } from 'lucide-react';
import { useState, type ReactNode } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router';
import { Badge } from '@/components/Badge';
import { Button, ButtonLink } from '@/components/Button';
import { DataTable, type Column } from '@/components/DataTable';
import { HeatScale, HeatValue } from '@/components/Heat';
import { Notice } from '@/components/Notice';
import { ColorMark } from '@/features/comparison/ColorMark';
import {
  codesOf,
  overlapPath,
  readComparison,
  sectorsOfPath,
  type Slots,
} from '@/features/comparison/comparison-search';
import {
  placeFunds,
  portfolioReasons,
  warningTexts,
  type Placed,
} from '@/features/comparison/describe-comparison';
import { FundSetPage } from '@/features/comparison/FundSetPage';
import { WeightBar } from '@/features/comparison/PortfolioCards';
import { PortfolioDates } from '@/features/comparison/PortfolioDates';
import { sectorsPath } from '@/features/funds/describe-fund';
import { formatDay, formatWeight } from '@/lib/format';
import type { SectorComparison, SectorFund, SectorPortfolio, SectorRow } from './sector-data';
import { useSectorComparison } from './use-sectors';

const SHOWN = 15;

/** The sectors of two to five disclosed portfolios. The funds are in the address. */
export function SectorsPage({ title, purpose }: { title: string; purpose: string }) {
  const [params] = useSearchParams();
  const navigate = useNavigate();
  const { slots, tooMany } = readComparison(params);
  return (
    <FundSetPage
      title={title}
      purpose={purpose}
      icon={ChartPie}
      slots={slots}
      tooMany={tooMany}
      onSlotsChange={(next) =>
        // At once, so that a second quick click adds to this list and not to the one before it.
        void navigate(sectorsOfPath(next), { preventScrollReset: true, flushSync: true })
      }
      answer={useSectorComparison(codesOf(slots))}
      footer="Sector weights describe what was disclosed. FundPulse does not say which mix is good, and does not know what suits you."
    >
      {(data, isUpdating) => <Results data={data} slots={slots} isUpdating={isUpdating} />}
    </FundSetPage>
  );
}

interface ResultsProps {
  data: SectorComparison;
  slots: Slots;
  isUpdating: boolean;
}

function Results({ data, slots, isUpdating }: ResultsProps) {
  const funds = placeFunds(slots, data.funds);
  const warnings = data.warnings.filter((warning) => warning !== 'DIFFERENT_INDUSTRY_NAMES');
  return (
    <>
      <PortfolioDates funds={funds} />
      {warnings.length > 0 && !isUpdating && (
        <Notice tone="warning" title="Keep this in mind">
          <ul className="grid list-disc gap-0.5 pl-4.5">
            {warnings.map((warning) => (
              <li key={warning}>{warningTexts[warning]}</li>
            ))}
          </ul>
        </Notice>
      )}
      <SectorHeatmap
        funds={funds}
        sectors={data.sectors}
        namesDiffer={data.warnings.includes('DIFFERENT_INDUSTRY_NAMES')}
      />
      <ConcentrationTable funds={funds} />
      <ButtonLink
        to={overlapPath(slots)}
        variant="secondary"
        icon={Layers}
        className="justify-self-start"
      >
        See the stocks these funds share
      </ButtonLink>
    </>
  );
}

interface SectorHeatmapProps {
  funds: readonly Placed<SectorFund>[];
  sectors: readonly SectorRow[];
  /** The names come from different fund houses. */
  namesDiffer: boolean;
}

/** One row for each sector name, on one scale for all funds. */
function SectorHeatmap({ funds, sectors, namesDiffer }: SectorHeatmapProps) {
  const [showsAll, setShowsAll] = useState(false);
  const disclosed = funds.filter(({ portfolio }) => typeof portfolio !== 'string');
  // The funds of the address before can still be here while others load.
  const rows = sectors.filter(({ weights }) =>
    disclosed.some(({ schemeCode }) => weights.has(schemeCode)),
  );
  const strongest = Math.max(
    0,
    ...rows.flatMap(({ weights }) => [...weights.values()].map(Number)),
  );
  const columns: Column<SectorRow>[] = [
    { id: 'sector', header: 'Sector', cell: ({ name }) => name },
    ...disclosed.map(({ schemeCode, shortName }): Column<SectorRow> => ({
      id: schemeCode,
      header: shortName,
      numeric: true,
      cell: ({ weights }) => {
        const percent = weights.get(schemeCode);
        return percent ? (
          <HeatValue percent={percent} strongest={strongest} />
        ) : (
          <span className="text-note text-muted">Not named</span>
        );
      },
    })),
    {
      id: 'spread',
      header: 'Largest minus smallest',
      numeric: true,
      cell: ({ spread }) =>
        spread ? (
          `${formatWeight(spread).replace('%', '')} points`
        ) : (
          <span className="text-note text-muted">Not in every portfolio</span>
        ),
    },
  ];
  return (
    <section className="grid grid-cols-1 gap-3">
      <div className="flex flex-wrap items-end justify-between gap-x-6 gap-y-2">
        <div>
          <h2 className="font-serif text-title font-semibold tracking-tight">Sector by sector</h2>
          <p className="max-w-[80ch] text-note text-muted">
            Shares only, in percent of net assets on the day of each portfolio.{' '}
            {namesDiffer &&
              'These fund houses name sectors in their own words. Rows are joined only when the names are equal, so “Not named” does not mean zero.'}
          </p>
        </div>
        {rows.length > 0 && <HeatScale strongest={strongest} />}
      </div>
      {rows.length === 0 ? (
        <p className="text-muted">None of these portfolios names a sector.</p>
      ) : (
        <DataTable
          caption="Weight of each sector by fund"
          columns={columns}
          rows={showsAll ? rows : rows.slice(0, SHOWN)}
          rowKey={({ name }) => name}
        />
      )}
      {rows.length > SHOWN && (
        <Button
          variant="quiet"
          className="justify-self-start"
          onClick={() => setShowsAll(!showsAll)}
        >
          {showsAll ? `Show the ${SHOWN} largest` : `Show all ${rows.length}`}
        </Button>
      )}
    </section>
  );
}

type Fund = Placed<SectorFund>;

function ConcentrationTable({ funds }: { funds: readonly Fund[] }) {
  const columns: Column<Fund>[] = [
    {
      id: 'fund',
      header: 'Fund',
      cell: ({ schemeCode, shortName, slot, amcName, ended }) => (
        <>
          <Link to={sectorsPath(schemeCode)} className="flex items-center gap-2.5 hover:underline">
            <ColorMark slot={slot} />
            <span className="min-w-0 break-words">{shortName}</span>
          </Link>
          <span className="block text-note font-normal text-muted">
            {amcName}
            {ended && '. Closed or merged'}
          </span>
        </>
      ),
    },
    {
      id: 'date',
      header: 'Portfolio of',
      cell: withPortfolio(({ asOfDate, overdue }) => (
        <>
          <span className="whitespace-nowrap">{formatDay(asOfDate)}</span>
          {overdue && (
            <span className="block">
              <Badge tone="warning">Newer one is due</Badge>
            </span>
          )}
        </>
      )),
    },
    {
      id: 'shares',
      header: 'In shares',
      numeric: true,
      cell: withPortfolio(({ sharesPercent, unnamedPercent }) => (
        <>
          {formatWeight(sharesPercent)}
          {Number(unnamedPercent) > 0 && (
            <span className="block text-note text-muted">
              {formatWeight(unnamedPercent)} without a sector
            </span>
          )}
        </>
      )),
    },
    {
      id: 'sectors',
      header: 'Sectors named',
      numeric: true,
      cell: withConcentration(({ sectors }) => sectors),
    },
    {
      id: 'largest',
      header: 'Largest sector',
      numeric: true,
      cell: withConcentration(({ largestPercent, largestName }, slot) => (
        <>
          <span className="font-semibold">{formatWeight(largestPercent)}</span>
          <WeightBar percent={largestPercent} longest={100} slot={slot} />
          <span className="block text-note break-words text-muted">{largestName}</span>
        </>
      )),
    },
    {
      id: 'three',
      header: '3 largest',
      numeric: true,
      cell: withConcentration(({ topThreePercent }, slot) => (
        <>
          <span className="font-semibold">{formatWeight(topThreePercent)}</span>
          <WeightBar percent={topThreePercent} longest={100} slot={slot} />
        </>
      )),
    },
  ];
  return (
    <section className="grid grid-cols-1 gap-3">
      <div>
        <h2 className="font-serif text-title font-semibold tracking-tight">Sector concentration</h2>
        <p className="max-w-[92ch] text-note text-muted">
          How much of each fund is in its largest sectors. Bars go up to 100%. It is shown only when
          at least 95% of the shares, by weight, have a sector. A house that uses narrow sector
          names looks less concentrated than one with broad names.
        </p>
      </div>
      <DataTable
        caption="Sector concentration of each fund"
        columns={columns}
        rows={funds}
        rowKey={({ schemeCode }) => schemeCode}
      />
    </section>
  );
}

const quiet = (text: string) => <span className="text-note text-muted">{text}</span>;

function withPortfolio(cell: (portfolio: SectorPortfolio, slot: number) => ReactNode) {
  return function PortfolioCell({ portfolio, slot }: Fund) {
    return typeof portfolio === 'string'
      ? quiet(portfolioReasons[portfolio])
      : cell(portfolio, slot);
  };
}

function withConcentration(
  cell: (
    concentration: Exclude<SectorPortfolio['concentration'], string>,
    slot: number,
  ) => ReactNode,
) {
  return withPortfolio(({ concentration }, slot) =>
    concentration === 'NO_SHARES'
      ? quiet('No shares with a weight')
      : concentration === 'INDUSTRIES_INCOMPLETE'
        ? quiet('Too many shares without a sector')
        : cell(concentration, slot),
  );
}
