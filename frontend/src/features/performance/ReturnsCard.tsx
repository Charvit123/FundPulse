import type { ReactNode } from 'react';
import { Badge } from '@/components/Badge';
import { Card, CardHeader } from '@/components/Card';
import { DataTable, type Column } from '@/components/DataTable';
import { Notice } from '@/components/Notice';
import { EmptyState, ErrorState } from '@/components/PanelState';
import { LoadingState } from '@/components/Skeleton';
import { formatDay } from '@/lib/format';
import {
  describeMissing,
  describeUnavailable,
  LARGE_CHANGE,
  periodLabels,
} from './describe-performance';
import type { DatedNav, Performance, PeriodReturn } from './performance-data';
import { ReturnValue } from '@/components/ReturnValue';
import { usePerformance } from './use-performance';

interface ReturnsCardProps {
  schemeCode: string;
  /** Leads to an option that has returns, when this one has none. */
  alternative?: ReactNode;
}

export function ReturnsCard({ schemeCode, alternative }: ReturnsCardProps) {
  const { data, error, refetch } = usePerformance(schemeCode);
  return (
    <Card>
      <CardHeader
        title="Returns"
        description={
          data?.endDate
            ? `Up to the latest NAV, ${formatDay(data.endDate)}. From official NAVs only.`
            : 'From official NAVs only.'
        }
        aside={data?.demo && <Badge tone="gold">Demo data, not real returns</Badge>}
      />
      {!data ? (
        error ? (
          <ErrorState error={error} onRetry={() => void refetch()} />
        ) : (
          <LoadingState label="returns" rows={8} />
        )
      ) : data.unavailable ? (
        <EmptyState {...describeUnavailable(data.unavailable)} action={alternative} />
      ) : (
        <Returns performance={data} refreshFailed={Boolean(error)} />
      )}
    </Card>
  );
}

function Returns({
  performance,
  refreshFailed,
}: {
  performance: Performance;
  refreshFailed: boolean;
}) {
  const { periods, firstNavDate, sources } = performance;
  return (
    <div className="grid grid-cols-1 gap-3.5">
      {refreshFailed && (
        <Notice tone="warning" live title="The returns could not be refreshed">
          They may be out of date.
        </Notice>
      )}
      <DataTable
        caption="Returns by period"
        columns={columns(firstNavDate)}
        rows={periods}
        rowKey={({ period }) => period}
      />
      {periods.some(({ largeChange }) => largeChange) && (
        <Notice tone="warning" title="A period has an unusually large NAV change">
          {LARGE_CHANGE}
        </Notice>
      )}
      <p className="text-note text-muted">{sources.join('. ')}</p>
    </div>
  );
}

const columns = (firstNavDate: string | null): Column<PeriodReturn>[] => [
  { id: 'period', header: 'Period', cell: ({ period }) => periodLabels[period] },
  {
    id: 'return',
    header: 'Whole period',
    numeric: true,
    cell: (row) =>
      row.returnPercent ? (
        <>
          <ReturnValue percent={row.returnPercent} />
          {row.largeChange && (
            <span className="block">
              <Badge tone="warning">Large NAV change</Badge>
            </span>
          )}
        </>
      ) : (
        <span className="text-muted">{describeMissing(row, firstNavDate)}</span>
      ),
  },
  {
    id: 'annualised',
    header: 'Per year (CAGR)',
    numeric: true,
    cell: (row) =>
      row.annualisedPercent ? (
        <ReturnValue percent={row.annualisedPercent} />
      ) : (
        <span className="text-muted">
          {row.unavailable ? 'Not calculated' : 'Only for over 1 year'}
        </span>
      ),
  },
  { id: 'from', header: 'From', cell: (row) => <DatedValue nav={row.start} /> },
  { id: 'to', header: 'To', cell: (row) => <DatedValue nav={row.end} /> },
];

function DatedValue({ nav }: { nav: DatedNav | null }) {
  if (!nav) return <span className="text-muted">Not calculated</span>;
  return (
    <>
      <span className="whitespace-nowrap">{formatDay(nav.navDate)}</span>
      <span className="block text-note text-muted">₹{nav.value}</span>
    </>
  );
}
