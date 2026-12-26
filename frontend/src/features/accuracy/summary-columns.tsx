import type { Column } from '@/components/DataTable';
import { formatCoverage, formatWeight } from '@/lib/format';
import type { AccuracyStatistics, AccuracySummary } from './accuracy-data';

type WithSummary = { summary: AccuracySummary };

const figure = (
  id: string,
  header: string,
  show: (statistics: AccuracyStatistics) => string,
): Column<WithSummary> => ({
  id,
  header,
  numeric: true,
  cell: ({ summary: { statistics, requiredDays } }) =>
    statistics ? (
      show(statistics)
    ) : (
      <span className="text-note text-muted">Needs {requiredDays} days</span>
    ),
});

/** The same figures for a fund and for a group of comparisons. */
export const summaryColumns: Column<WithSummary>[] = [
  {
    id: 'days',
    header: 'Days compared',
    numeric: true,
    cell: ({ summary }) => (
      <>
        {summary.days.toLocaleString('en-IN')}
        {summary.excluded > 0 && (
          <span className="block text-note text-muted">
            {summary.excluded.toLocaleString('en-IN')} left out
          </span>
        )}
      </>
    ),
  },
  figure('median', 'Median error', ({ error }) => formatWeight(error.median)),
  figure('percentile95', '95th percentile', ({ error }) => formatWeight(error.percentile95)),
  figure('noChange', 'Median of “no change”', ({ noChange }) => formatWeight(noChange.median)),
  figure('coverage', 'Average coverage', ({ averageCoverage }) => formatCoverage(averageCoverage)),
];
