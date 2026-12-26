/* eslint-disable jsx-a11y/no-noninteractive-tabindex, jsx-a11y/no-redundant-roles, jsx-a11y/no-interactive-element-to-noninteractive-role --
   Browsers drop table semantics when rows are laid out as blocks, so the roles are written out.
   The keyboard must be able to scroll the table, so its region takes focus. */
import type { ReactNode } from 'react';
import { Link } from 'react-router';
import { Badge } from '@/components/Badge';
import { ReturnValue } from '@/components/ReturnValue';
import { describePlan, fundPath } from '@/features/funds/describe-fund';
import { periodLabels } from '@/features/performance/describe-performance';
import type { ReturnPeriod } from '@/features/performance/performance-data';
import { noMetricTexts } from '@/features/risk/describe-risk';
import { formatDay, formatWeight } from '@/lib/format';
import { ColorMark } from './ColorMark';
import type { ComparedPortfolio } from './comparison-data';
import { portfolioReasons, returnReasons, type PlacedFund } from './describe-comparison';

interface Metric {
  label: string;
  /** Returning null shows "Not stated". A missing value is never blank or zero. */
  cell: (fund: PlacedFund) => ReactNode;
  numeric?: boolean;
}

interface MetricGroup {
  title: string;
  metrics: readonly Metric[];
}

const PERIODS: readonly ReturnPeriod[] = ['1W', '1M', '3M', '6M', '1Y', '3Y', '5Y', '10Y'];

const RISK_PERIODS = ['1Y', '3Y', '5Y'] as const;

const groups = (returnsEndDate: string | null, riskEndDate: string | undefined): MetricGroup[] => [
  {
    title: 'Scheme',
    metrics: [
      { label: 'AMC', cell: (fund) => fund.amcName },
      { label: 'Category', cell: (fund) => fund.categoryName },
      { label: 'Plan and option', cell: describePlan },
      { label: 'Stated benchmark', cell: (fund) => fund.benchmarkName },
      {
        label: 'Latest official NAV',
        numeric: true,
        cell: ({ officialNav }) =>
          officialNav ? (
            <>
              <span className="font-semibold">₹{officialNav.value}</span>
              <DateNote>{formatDay(officialNav.navDate)}</DateNote>
            </>
          ) : (
            <Missing>Not available</Missing>
          ),
      },
    ],
  },
  {
    title: returnsEndDate ? `Returns up to ${formatDay(returnsEndDate)}` : 'Returns',
    metrics: PERIODS.map((period) => ({
      label: `${periodLabels[period]}${['3Y', '5Y', '10Y'].includes(period) ? ', per year' : ''}`,
      numeric: true,
      cell: (fund) => <ReturnCell fund={fund} period={period} />,
    })),
  },
  {
    title: riskEndDate ? `Risk in the weeks up to ${formatDay(riskEndDate)}` : 'Risk',
    metrics: [
      ...RISK_PERIODS.map((period) => ({
        label: `Standard deviation, ${periodLabels[period]}`,
        numeric: true,
        cell: (fund: PlacedFund) => (
          <RiskCell fund={fund} period={period} figure="standardDeviation" />
        ),
      })),
      ...RISK_PERIODS.map((period) => ({
        label: `Maximum drawdown, ${periodLabels[period]}`,
        numeric: true,
        cell: (fund: PlacedFund) => (
          <RiskCell fund={fund} period={period} figure="maximumDrawdown" />
        ),
      })),
    ],
  },
  {
    title: 'Latest disclosed portfolio',
    metrics: [
      {
        label: 'Portfolio of',
        numeric: true,
        cell: withPortfolio(({ asOfDate, ageDays, overdue }) => (
          <>
            <span className="font-semibold">{formatDay(asOfDate)}</span>
            <Small>{ageDays === 1 ? '1 day old' : `${ageDays} days old`}</Small>
            {overdue && <Badge tone="warning">Newer one is due</Badge>}
          </>
        )),
      },
      {
        label: 'Lines in the portfolio',
        numeric: true,
        cell: withPortfolio(({ holdings, holdingsWithoutWeight }) => (
          <>
            {holdings}
            {holdingsWithoutWeight > 0 && (
              <Small>{holdingsWithoutWeight} without a weight, not counted below</Small>
            )}
          </>
        )),
      },
      {
        label: 'Largest holding',
        numeric: true,
        cell: withPortfolio(({ largestPercent }) => <WeightCell percent={largestPercent} />),
      },
      {
        label: '10 largest together',
        numeric: true,
        cell: withPortfolio(({ topTenPercent }) => <WeightCell percent={topTenPercent} />),
      },
    ],
  },
];

interface ComparisonTableProps {
  funds: readonly PlacedFund[];
  returnsEndDate: string | null;
}

/** Funds are columns and figures are rows. On phones, each figure is a block that lists the funds. No value is marked as best. */
export function ComparisonTable({ funds, returnsEndDate }: ComparisonTableProps) {
  const riskEndDate = funds.flatMap(({ risk }) => risk.periods)[0]?.endDate;
  return (
    <div className="rounded-card border border-line bg-card shadow-card">
      {/* Five funds need more width than a tablet has. */}
      <div
        role="region"
        aria-label="Figures side by side"
        tabIndex={0}
        className="overflow-x-auto rounded-card desktop:overflow-visible"
      >
        <table
          role="table"
          className="w-full table-fixed border-collapse max-tablet:block tablet:min-w-[44rem]"
        >
          <caption className="sr-only">Figures of each fund side by side</caption>
          <thead role="rowgroup" className="max-tablet:sr-only">
            <tr role="row">
              <th
                role="columnheader"
                scope="col"
                className={`${headerCell} left-0 z-2 rounded-tl-card pl-6 text-left tablet:sticky`}
              >
                Figure
              </th>
              {funds.map(({ schemeCode, shortName, slot, ended }) => (
                <th
                  key={schemeCode}
                  role="columnheader"
                  scope="col"
                  className={`${headerCell} text-right last:rounded-tr-card last:pr-6`}
                >
                  <span className="mb-1 flex justify-end">
                    <ColorMark slot={slot} />
                  </span>
                  <Link to={fundPath(schemeCode)} className="text-ink hover:underline">
                    {shortName}
                  </Link>
                  {ended && <span className="block">Closed or merged</span>}
                </th>
              ))}
            </tr>
          </thead>
          {groups(returnsEndDate, riskEndDate).map(({ title, metrics }) => (
            <tbody
              key={title}
              role="rowgroup"
              className="max-tablet:block last:[&>tr:last-child>th]:rounded-bl-card"
            >
              <tr role="row" className="max-tablet:block">
                <th
                  role="columnheader"
                  scope="colgroup"
                  colSpan={funds.length + 1}
                  className="px-6 pt-6 pb-2 text-left font-serif text-title font-semibold tracking-tight max-tablet:block max-tablet:px-4.5"
                >
                  {title}
                </th>
              </tr>
              {metrics.map((metric) => (
                <MetricRow key={metric.label} metric={metric} funds={funds} />
              ))}
            </tbody>
          ))}
        </table>
      </div>
    </div>
  );
}

const headerCell =
  'bg-card px-3 py-3 align-bottom text-note font-semibold text-muted desktop:sticky desktop:top-(--shell-top) desktop:z-1';

function MetricRow({ metric, funds }: { metric: Metric; funds: readonly PlacedFund[] }) {
  const { label, cell, numeric } = metric;
  return (
    <tr
      role="row"
      className="group border-t border-line max-tablet:block max-tablet:px-4.5 max-tablet:py-3"
    >
      <th
        role="rowheader"
        scope="row"
        className="left-0 z-1 bg-card py-3 pr-3 pl-6 text-left align-top font-semibold max-tablet:mb-1 max-tablet:block max-tablet:p-0 tablet:sticky"
      >
        {label}
      </th>
      {funds.map((fund) => (
        <td
          key={fund.schemeCode}
          role="cell"
          className="px-3 py-3 text-right align-top break-words transition-colors group-hover:bg-chip/60 last:pr-6 max-tablet:flex max-tablet:items-baseline max-tablet:justify-between max-tablet:gap-4 max-tablet:px-0! max-tablet:py-1"
        >
          <span
            className="flex min-w-0 items-center gap-2 text-left text-note text-muted tablet:hidden"
            aria-hidden
          >
            <ColorMark slot={fund.slot} />
            {fund.shortName}
          </span>
          <span className={numeric ? 'block' : 'block max-w-[60%] tablet:max-w-none'}>
            {cell(fund) ?? <Missing>Not stated</Missing>}
          </span>
        </td>
      ))}
    </tr>
  );
}

function withPortfolio(cell: (portfolio: ComparedPortfolio) => ReactNode) {
  return function PortfolioCell({ portfolio }: PlacedFund) {
    return typeof portfolio === 'string' ? (
      <Missing>{portfolioReasons[portfolio]}</Missing>
    ) : (
      cell(portfolio)
    );
  };
}

function ReturnCell({ fund, period }: { fund: PlacedFund; period: ReturnPeriod }) {
  const { unavailable, periods } = fund.returns;
  const result = periods.find((item) => item.period === period);
  const percent = result?.annualisedPercent ?? result?.returnPercent;
  if (!result?.startDate || !percent) {
    return <Missing>{returnReasons[unavailable ?? result?.unavailable ?? 'NO_NAV']}</Missing>;
  }
  return (
    <>
      <ReturnValue percent={percent} />
      <DateNote>from {formatDay(result.startDate)}</DateNote>
      {result.largeChange && <Badge tone="warning">Large change</Badge>}
    </>
  );
}

interface RiskCellProps {
  fund: PlacedFund;
  period: (typeof RISK_PERIODS)[number];
  figure: 'standardDeviation' | 'maximumDrawdown';
}

function RiskCell({ fund: { risk }, period, figure }: RiskCellProps) {
  const result = risk.periods.find((item) => item.period === period);
  const percent = result?.[figure];
  if (!result || !percent) {
    return (
      <Missing>
        {result?.unavailable
          ? noMetricTexts[result.unavailable]
          : returnReasons[risk.unavailable ?? 'NO_NAV']}
      </Missing>
    );
  }
  return (
    <>
      <span className="font-semibold">{formatWeight(percent)}</span>
      {figure === 'standardDeviation' && <Small>per year</Small>}
      {result.largeChange && <Badge tone="warning">Large change</Badge>}
    </>
  );
}

function WeightCell({ percent }: { percent: string | null }) {
  return percent ? (
    <span className="font-semibold">{formatWeight(percent)}</span>
  ) : (
    <Missing>No weights disclosed</Missing>
  );
}

const Small = ({ children }: { children: ReactNode }) => (
  <span className="block text-note text-muted">{children}</span>
);

/** Stays on one line on phones, where the name of the fund beside it can wrap. */
const DateNote = ({ children }: { children: ReactNode }) => (
  <span className="block text-note text-muted max-tablet:whitespace-nowrap">{children}</span>
);

const Missing = ({ children }: { children: ReactNode }) => (
  <span className="text-note text-muted">{children}</span>
);
