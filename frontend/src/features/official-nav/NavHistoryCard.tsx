import { Badge } from '@/components/Badge';
import { Button } from '@/components/Button';
import { Card, CardHeader } from '@/components/Card';
import { DataTable, type Column } from '@/components/DataTable';
import { Notice } from '@/components/Notice';
import { Pagination } from '@/components/Pagination';
import { EmptyState, ErrorState } from '@/components/PanelState';
import { LoadingState } from '@/components/Skeleton';
import { formatDay } from '@/lib/format';
import { HISTORY_SIZES, type OfficialNav } from './nav-data';
import { useNavHistory } from './use-official-nav';

const columns: Column<OfficialNav>[] = [
  { id: 'date', header: 'NAV date', cell: (nav) => formatDay(nav.navDate) },
  {
    id: 'nav',
    header: 'Official NAV',
    numeric: true,
    cell: (nav) => (
      <span className="inline-flex flex-wrap items-center gap-2 tablet:justify-end">
        {nav.corrected && <Badge>Corrected</Badge>}₹{nav.value}
      </span>
    ),
  },
];

interface NavHistoryCardProps {
  schemeCode: string;
  page: number;
  size: number;
  onChange: (change: { page: number; size?: number }) => void;
}

export function NavHistoryCard({ schemeCode, page, size, onChange }: NavHistoryCardProps) {
  const { data, error, isPlaceholderData, refetch } = useNavHistory(schemeCode, page, size);
  const failed = error && (!data || isPlaceholderData);

  return (
    <Card>
      <CardHeader
        title="Official NAV history"
        description="Newest first. Days without a published NAV are left out, never filled in."
      />
      {failed ? (
        <ErrorState error={error} onRetry={() => void refetch()} />
      ) : !data ? (
        <LoadingState label="NAV history" rows={6} />
      ) : data.total === 0 ? (
        <EmptyState title="There is no NAV history yet" />
      ) : data.navs.length === 0 ? (
        <EmptyState
          title="This page of the history does not exist"
          action={
            <Button variant="secondary" onClick={() => onChange({ page: 1 })}>
              Go to the newest NAVs
            </Button>
          }
        />
      ) : (
        <div className="grid gap-4.5" aria-busy={isPlaceholderData}>
          {error && (
            <Notice tone="warning" live title="The history could not be refreshed">
              It may be out of date.
            </Notice>
          )}
          <DataTable
            caption="Official NAV history"
            columns={columns}
            rows={data.navs}
            rowKey={(nav) => nav.navDate}
          />
          <p className="text-note text-muted">{data.sources.join('. ')}</p>
          <Pagination
            page={page}
            size={size}
            total={data.total}
            sizes={HISTORY_SIZES}
            onPageChange={(next) => onChange({ page: next })}
            onSizeChange={(next) => onChange({ page: 1, size: next })}
          />
        </div>
      )}
    </Card>
  );
}
