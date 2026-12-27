import { RotateCw } from 'lucide-react';
import { Button } from '@/components/Button';
import { Card } from '@/components/Card';
import { DataTable, type Column } from '@/components/DataTable';
import { SelectField } from '@/components/Field';
import { Pagination } from '@/components/Pagination';
import { ErrorState } from '@/components/PanelState';
import { LoadingState } from '@/components/Skeleton';
import { formatIstMoment } from '@/lib/format';
import { RUN_STATUSES, type JobRun } from './admin-data';
import { formatCount, formatDuration, jobName, statusName } from './describe-operations';
import { RunBadge } from './RunBadge';
import { useRuns } from './use-admin';
import { LAST_PAGE, PAGE_SIZES, useAdminPage } from './use-admin-page';

/** Jobs that keep a list of their runs. */
const LISTED = [
  'STOCK_PRICES',
  'DAILY_STOCK_PRICES',
  'OFFICIAL_NAV',
  'FUND_DATA',
  'INDICATIVE_NAV',
  'RECONCILIATION',
  'STOCK_ISINS',
  'PORTFOLIO_DISCLOSURE',
];
const NEEDS_FILE = ['STOCK_ISINS', 'PORTFOLIO_DISCLOSURE'];

/** Logs of the runs. A failed one can be repeated here, unless it needs a file. */
export function RunList({ onRunAgain }: { onRunAgain?: (job: string) => void }) {
  const { params, change, page, size } = useAdminPage();
  const job = LISTED.find((value) => value === params.get('job'));
  const status = RUN_STATUSES.find((value) => value === params.get('status'));
  const { data, error, refetch, dataUpdatedAt } = useRuns({ job, status, page, size });
  const now = new Date(dataUpdatedAt);

  const columns: Column<JobRun>[] = [
    {
      id: 'job',
      header: 'Run',
      cell: (run) => (
        <>
          {jobName(run.job)}
          <span className="block text-note font-medium text-muted">
            Run {run.id}
            {run.provider && ` from ${run.provider}`}
          </span>
        </>
      ),
    },
    { id: 'status', header: 'Status', cell: (run) => <RunBadge status={run.status} /> },
    {
      id: 'started',
      header: 'Started',
      cell: (run) => (
        <>
          {formatIstMoment(run.startedAt, now)}
          <span className="block text-note text-muted">
            {run.startedBy === 'OPERATOR' ? 'By an operator' : 'By the schedule'}
          </span>
        </>
      ),
    },
    {
      id: 'duration',
      header: 'Took',
      numeric: true,
      cell: ({ startedAt, finishedAt }) =>
        finishedAt ? formatDuration(finishedAt.getTime() - startedAt.getTime()) : 'Not ended',
    },
    { id: 'accepted', header: 'Used', numeric: true, cell: (run) => formatCount(run.accepted) },
    {
      id: 'rejected',
      header: 'Not used',
      numeric: true,
      cell: (run) => formatCount(run.rejected),
    },
    {
      id: 'message',
      header: 'Message',
      cell: (run) => (
        <span className="grid justify-items-start gap-2">
          <span className="max-w-[48ch] text-note break-words">{run.message ?? 'None'}</span>
          {onRunAgain && run.status === 'FAILED' && !NEEDS_FILE.includes(run.job) && (
            <Button
              variant="secondary"
              icon={RotateCw}
              aria-label={`Run again: ${jobName(run.job)}, after run ${run.id}`}
              onClick={() => onRunAgain(run.job)}
            >
              Run again
            </Button>
          )}
        </span>
      ),
    },
  ];

  return (
    <section className="grid gap-3">
      <h2 className="font-serif text-title font-semibold tracking-tight">Runs</h2>
      <div className="flex flex-wrap gap-4">
        <SelectField
          label="Job"
          value={job ?? ''}
          options={[
            { value: '', label: 'All jobs' },
            ...LISTED.map((value) => ({ value, label: jobName(value) })),
          ]}
          onChange={(event) => change('job', event.target.value)}
        />
        <SelectField
          label="Status"
          value={status ?? ''}
          options={[
            { value: '', label: 'All' },
            ...RUN_STATUSES.map((value) => ({ value, label: statusName[value] })),
          ]}
          onChange={(event) => change('status', event.target.value)}
        />
      </div>
      {data && data.rows.length > 0 ? (
        <>
          <DataTable
            caption="Runs, newest first"
            columns={columns}
            rows={data.rows}
            rowKey={(run) => `${run.job} ${run.id}`}
          />
          <Pagination
            page={page}
            size={size}
            total={Math.min(data.total, LAST_PAGE * size)}
            sizes={PAGE_SIZES}
            onPageChange={(next) => change('page', String(next))}
            onSizeChange={(next) => change('size', String(next))}
          />
        </>
      ) : (
        <Card>
          {data ? (
            <p className="text-muted">No runs match.</p>
          ) : error ? (
            <ErrorState error={error} onRetry={() => void refetch()} />
          ) : (
            <LoadingState label="runs" />
          )}
        </Card>
      )}
    </section>
  );
}
