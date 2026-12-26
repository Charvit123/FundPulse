import { FileSearch } from 'lucide-react';
import { Button } from '@/components/Button';
import { Card } from '@/components/Card';
import { ChoiceBar } from '@/components/ChoiceBar';
import { DataTable, type Column } from '@/components/DataTable';
import { PageContainer } from '@/components/Page';
import { Pagination } from '@/components/Pagination';
import { EmptyState, ErrorState } from '@/components/PanelState';
import { LoadingState } from '@/components/Skeleton';
import { formatDay, formatIstMoment } from '@/lib/format';
import { REJECTED_KINDS, type RejectedEntry } from './admin-data';
import { kindName, rejectionText } from './describe-operations';
import { RunResult } from './RunResult';
import { useCanChange } from './use-account';
import { useReadFileAgain, useRejectedData } from './use-admin';
import { PAGE_SIZES, useAdminPage } from './use-admin-page';

/** Data that arrived but could not be used, so that its cause can be repaired. */
export function RejectedDataPage() {
  const { params, change, page, size } = useAdminPage();
  const kind = REJECTED_KINDS.find((value) => value === params.get('kind')) ?? 'STOCK_PRICES';
  const { data, error, refetch, dataUpdatedAt } = useRejectedData(kind, page, size);
  const canChange = useCanChange();
  const readAgain = useReadFileAgain();
  const now = new Date(dataUpdatedAt);
  const isPortfolio = kind === 'PORTFOLIO_DISCLOSURE';

  const columns: Column<RejectedEntry>[] = [
    {
      id: 'key',
      header: isPortfolio ? 'Place in the file' : kind === 'STOCK_PRICES' ? 'Stock' : 'Scheme code',
      cell: (entry) => (
        <>
          <span className="break-words">{entry.key}</span>
          <span className="block text-note font-medium break-words text-muted">
            {entry.fileName ?? entry.provider}
          </span>
        </>
      ),
    },
    {
      id: 'reason',
      header: 'Reason',
      cell: ({ reason, effect }) => (
        <>
          {rejectionText(reason)}
          {effect && <span className="block text-note text-muted">{rejectionText(effect)}</span>}
        </>
      ),
    },
    ...(kind === 'STOCK_PRICES'
      ? [
          {
            id: 'date',
            header: 'Price date',
            cell: ({ dataDate }: RejectedEntry) => dataDate && formatDay(dataDate),
          },
        ]
      : [
          {
            id: 'source',
            header: 'Original text',
            cell: ({ sourceText }: RejectedEntry) =>
              sourceText && (
                <span className="block max-w-[48ch] text-note break-words">{sourceText}</span>
              ),
          },
        ]),
    {
      id: 'seen',
      header: 'Last seen',
      cell: ({ firstSeenAt, lastSeenAt }) => (
        <>
          {formatIstMoment(lastSeenAt, now)}
          <span className="block text-note text-muted">
            First {formatIstMoment(firstSeenAt, now)}
          </span>
        </>
      ),
    },
    ...(isPortfolio && canChange
      ? [
          {
            id: 'again',
            header: 'Controls',
            cell: ({ fileId, fileName }: RejectedEntry) =>
              fileId !== null && (
                <Button
                  variant="secondary"
                  icon={FileSearch}
                  disabled={readAgain.isPending}
                  aria-label={`Read file again: ${fileName ?? fileId}`}
                  onClick={() => readAgain.mutate(fileId)}
                >
                  Read file again
                </Button>
              ),
          },
        ]
      : []),
  ];

  return (
    <PageContainer
      title="Rejected data"
      purpose="Data that arrived but could not be used. It is never replaced by a guess. A problem that comes back is one entry."
    >
      <div className="justify-self-start">
        <ChoiceBar
          label="Kind of data"
          choices={REJECTED_KINDS.map((value) => ({ value, label: kindName[value] }))}
          value={kind}
          onChange={(value) => change('kind', value)}
        />
      </div>
      {isPortfolio && canChange && (
        <p className="max-w-[92ch] text-muted">
          After you have repaired the cause, such as a missing fund name, read the stored file
          again. It is refused when a later file has already replaced it.
        </p>
      )}
      {isPortfolio && !readAgain.isPending && (
        <RunResult name="Reading the file again" answer={readAgain.data} error={readAgain.error} />
      )}
      {data && data.rows.length > 0 ? (
        <>
          <DataTable
            caption={`Rejected data: ${kindName[kind]}`}
            columns={columns}
            rows={data.rows}
            rowKey={(entry) =>
              `${entry.provider} ${entry.fileId ?? ''} ${entry.key} ${entry.reason} ${entry.sourceText ?? ''}`
            }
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
            <EmptyState title="Nothing was rejected" />
          ) : error ? (
            <ErrorState error={error} onRetry={() => void refetch()} />
          ) : (
            <LoadingState label="rejected data" />
          )}
        </Card>
      )}
    </PageContainer>
  );
}
