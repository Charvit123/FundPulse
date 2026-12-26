import { useState, type ReactNode } from 'react';
import { DataTable, type Column } from '@/components/DataTable';
import { EstimateDisclaimer } from '@/components/EstimateDisclaimer';
import { Pagination } from '@/components/Pagination';
import {
  formatCoverage,
  formatDay,
  formatIstTime,
  formatPercent,
  formatRupees,
} from '@/lib/format';
import type { DayResult, NavComparison } from './accuracy-data';
import { whyLeftOut } from './describe-accuracy';

const PAGE_SIZES = [25, 50, 100] as const;

const compared = (
  id: string,
  header: string,
  show: (comparison: NavComparison) => ReactNode,
): Column<DayResult> => ({
  id,
  header,
  numeric: true,
  cell: ({ comparison }) =>
    comparison ? show(comparison) : <span className="text-note text-muted">Left out</span>,
});

const columns: Column<DayResult>[] = [
  {
    id: 'date',
    header: 'Day',
    cell: (result) => (
      <>
        <span className="whitespace-nowrap">{formatDay(result.date)}</span>
        <span className="block text-note font-medium text-muted">
          {whyLeftOut(result) ??
            (result.valuationAt && `Prices to ${formatIstTime(result.valuationAt)}`)}
        </span>
      </>
    ),
  },
  compared('estimate', 'Indicative NAV', ({ indicativeNav, estimatedChange }) => (
    <Value main={formatRupees(indicativeNav)} detail={formatPercent(estimatedChange)} />
  )),
  compared('official', 'Official NAV', ({ officialNav, officialChange }) => (
    <Value main={`₹${officialNav}`} detail={formatPercent(officialChange)} />
  )),
  compared('error', 'Error', ({ signedError, errorPercent }) => (
    <Value main={formatPercent(errorPercent)} detail={signedRupees(signedError)} />
  )),
  compared('noChange', 'Error of “no change”', ({ noChangeErrorPercent }) =>
    formatPercent(noChangeErrorPercent),
  ),
  compared('coverage', 'Coverage', ({ coverage }) => formatCoverage(coverage)),
  compared('portfolio', 'Portfolio', ({ portfolioDate, portfolioAgeDays }) => (
    <Value main={formatDay(portfolioDate)} detail={`${portfolioAgeDays} days old`} />
  )),
];

/** Every day of the period, with the reason beside each one that was left out. */
export function DayTable({ results }: { results: readonly DayResult[] }) {
  const [page, setPage] = useState(1);
  const [size, setSize] = useState<number>(PAGE_SIZES[0]);
  // The days can become fewer while the page is open.
  const shown = Math.max(1, Math.min(page, Math.ceil(results.length / size)));
  return (
    <section className="grid grid-cols-1 gap-3">
      <div>
        <h2 className="font-serif text-title font-semibold tracking-tight">Every day</h2>
        <p className="max-w-[92ch] text-note text-muted">
          Newest first. An error with a plus means that the estimate was too high. Changes are since
          the official NAV of the previous trading day.
        </p>
      </div>
      <DataTable
        caption="Estimate and official NAV by day"
        columns={columns}
        rows={results.slice((shown - 1) * size, shown * size)}
        rowKey={({ date }) => date}
      />
      <Pagination
        page={shown}
        size={size}
        total={results.length}
        sizes={PAGE_SIZES}
        onPageChange={setPage}
        onSizeChange={(next) => {
          setSize(next);
          setPage(1);
        }}
      />
      <EstimateDisclaimer className="text-muted" />
    </section>
  );
}

function Value({ main, detail }: { main: string; detail: string }) {
  return (
    <>
      <span className="font-semibold whitespace-nowrap">{main}</span>
      <span className="block text-note whitespace-nowrap text-muted">{detail}</span>
    </>
  );
}

/** "+₹0.0132", with every decimal, because errors are often below one paisa. */
const signedRupees = (rupees: string): string =>
  rupees.startsWith('-') ? `-₹${rupees.slice(1)}` : `${Number(rupees) === 0 ? '' : '+'}₹${rupees}`;
