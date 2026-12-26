import { Card } from '@/components/Card';
import { DataTable, type Column } from '@/components/DataTable';
import { PageContainer } from '@/components/Page';
import { Pagination } from '@/components/Pagination';
import { EmptyState, ErrorState } from '@/components/PanelState';
import { LoadingState } from '@/components/Skeleton';
import { formatIstDate, formatIstTime } from '@/lib/format';
import type { AuditEntry } from './admin-data';
import { actionName, outcomeName, targetName } from './describe-operations';
import { useAuditLog } from './use-admin';
import { PAGE_SIZES, useAdminPage } from './use-admin-page';

/** Who changed what. The database refuses to change or delete an entry. */
export function AuditLogPage() {
  const { change, page, size } = useAdminPage();
  const { data, error, refetch } = useAuditLog(page, size);

  const columns: Column<AuditEntry>[] = [
    { id: 'at', header: 'Time', cell: ({ at }) => `${formatIstDate(at)}, ${formatIstTime(at)}` },
    { id: 'actor', header: 'Who', cell: ({ actor }) => actorName(actor) },
    {
      id: 'action',
      header: 'Action',
      cell: ({ action, target }) => (
        <>
          {actionName(action)}
          {target && (
            <span className="block text-note break-words text-muted">{targetName(target)}</span>
          )}
        </>
      ),
    },
    { id: 'outcome', header: 'Outcome', cell: ({ outcome }) => outcomeName(outcome) },
    { id: 'details', header: 'Details', cell: (entry) => <Details entry={entry} /> },
  ];

  return (
    <PageContainer
      title="Audit log"
      purpose="Sign-ins and changes by operators, newest first. Work that takes time has one entry at its start and one with its outcome."
    >
      {data && data.rows.length > 0 ? (
        <>
          <DataTable
            caption="Audit log, newest first"
            columns={columns}
            rows={data.rows}
            rowKey={({ id }) => String(id)}
          />
          <Pagination
            page={page}
            size={size}
            total={data.total}
            sizes={PAGE_SIZES}
            onPageChange={(next) => change('page', String(next))}
            onSizeChange={(next) => change('size', String(next))}
          />
        </>
      ) : (
        <Card>
          {data ? (
            <EmptyState title="No entries on this page" />
          ) : error ? (
            <ErrorState error={error} onRetry={() => void refetch()} />
          ) : (
            <LoadingState label="audit log" />
          )}
        </Card>
      )}
    </PageContainer>
  );
}

const actorName = (actor: string) =>
  actor === 'token' ? 'Access token' : actor === 'command' ? 'Server command' : actor;

/** The input as it was recorded. It never has passwords or keys. */
function Details({ entry: { details, requestId } }: { entry: AuditEntry }) {
  const hasDetails = details !== null && JSON.stringify(details) !== '{}';
  if (!hasDetails && !requestId) return <span className="text-muted">None</span>;
  return (
    <details>
      <summary className="min-h-6 font-semibold underline">Show</summary>
      {hasDetails && (
        <pre className="mt-1 max-w-[48ch] text-note break-words whitespace-pre-wrap">
          {JSON.stringify(details, null, 2)}
        </pre>
      )}
      {requestId && <p className="text-note break-all text-muted">Request {requestId}</p>}
    </details>
  );
}
