import { useState } from 'react';
import { Badge } from '@/components/Badge';
import { DataTable, type Column } from '@/components/DataTable';
import { Pagination } from '@/components/Pagination';
import { ErrorState } from '@/components/PanelState';
import { LoadingState } from '@/components/Skeleton';
import { formatDay } from '@/lib/format';
import { describeMissing } from './describe-performance';
import type { DailyNav } from './performance-data';
import { ReturnValue } from '@/components/ReturnValue';
import { useDailyNavs } from './use-performance';

const SIZES = [25, 50, 100] as const;

const columns: Column<DailyNav>[] = [
  { id: 'date', header: 'NAV date', cell: (nav) => formatDay(nav.navDate) },
  { id: 'nav', header: 'Official NAV', numeric: true, cell: (nav) => `₹${nav.value}` },
  {
    id: 'change',
    header: 'Change from the NAV before',
    numeric: true,
    cell: (nav) =>
      nav.returnPercent && nav.previousNavDate ? (
        <>
          <ReturnValue percent={nav.returnPercent} />{' '}
          <span className="block text-note text-muted">since {formatDay(nav.previousNavDate)}</span>
          {nav.largeChange && <Badge tone="warning">More than 20%</Badge>}
        </>
      ) : (
        <span className="text-muted">
          {nav.unavailable === 'NOT_ENOUGH_HISTORY' ? 'First NAV' : describeMissing(nav, null)}
        </span>
      ),
  },
];

/** The values of the NAV chart, with the return of each day. */
export function DailyNavTable({ schemeCode, from }: { schemeCode: string; from?: string }) {
  const [page, setPage] = useState(1);
  const [size, setSize] = useState<number>(SIZES[0]);
  const { data, error, isPlaceholderData, refetch } = useDailyNavs(schemeCode, from, page, size);

  if (error && (!data || isPlaceholderData)) {
    return <ErrorState error={error} onRetry={() => void refetch()} />;
  }
  if (!data) return <LoadingState label="NAV table" rows={6} />;
  return (
    <div className="grid grid-cols-1 gap-3.5" aria-busy={isPlaceholderData}>
      <DataTable
        caption="Official NAV and daily change"
        columns={columns}
        rows={data.days}
        rowKey={(nav) => nav.navDate}
      />
      <Pagination
        page={page}
        size={size}
        total={data.total}
        sizes={SIZES}
        onPageChange={setPage}
        onSizeChange={(next) => {
          setSize(next);
          setPage(1);
        }}
      />
    </div>
  );
}
