import { Pause, Play } from 'lucide-react';
import { useState } from 'react';
import { Badge } from '@/components/Badge';
import { Button } from '@/components/Button';
import { Card } from '@/components/Card';
import { DataTable, type Column } from '@/components/DataTable';
import { PageContainer } from '@/components/Page';
import { ErrorState } from '@/components/PanelState';
import { LoadingState } from '@/components/Skeleton';
import { formatIstMoment } from '@/lib/format';
import type { Job } from './admin-data';
import { jobName } from './describe-operations';
import { PauseDialog } from './PauseDialog';
import { RunBadge } from './RunBadge';
import { RunForDaysCard } from './RunForDaysCard';
import { RunList } from './RunList';
import { RunResult } from './RunResult';
import { useCanChange } from './use-account';
import { useJobs, useSetPause, useStartJob } from './use-admin';

export function JobsPage() {
  const { data: jobs, error, refetch, dataUpdatedAt } = useJobs();
  const canChange = useCanChange();
  const start = useStartJob();
  const setPause = useSetPause();
  const [pausing, setPausing] = useState<string | null>(null);
  const now = new Date(dataUpdatedAt);
  const run = (job: string) => start.mutate({ job });

  const columns: Column<Job>[] = [
    { id: 'job', header: 'Job', cell: ({ job }) => jobName(job) },
    { id: 'schedule', header: 'Schedule', cell: (job) => <Schedule job={job} now={now} /> },
    { id: 'last', header: 'Last run', cell: (job) => <LastRun job={job} now={now} /> },
    {
      id: 'success',
      header: 'Last success',
      cell: ({ lastSuccessAt }) => lastSuccessAt && formatIstMoment(lastSuccessAt, now),
    },
    ...(canChange
      ? [
          {
            id: 'controls',
            header: 'Controls',
            cell: (job: Job) => (
              <Controls
                job={job}
                busy={start.isPending || setPause.isPending}
                onRun={() => run(job.job)}
                onPause={() => setPausing(job.job)}
                onResume={() => setPause.mutate({ job: job.job, reason: null })}
              />
            ),
          },
        ]
      : []),
  ];

  return (
    <PageContainer
      title="Jobs"
      purpose="Background work that fetches data and calculates. Starting a job twice is safe: a second run at the same time is refused, and data that is already stored is not added again."
    >
      {start.isPending && (
        <p role="status" className="text-muted">
          Starting: {jobName(start.variables.job)}
        </p>
      )}
      {!start.isPending && start.variables && (
        <RunResult name={jobName(start.variables.job)} answer={start.data} error={start.error} />
      )}
      {setPause.variables?.reason === null && (
        <RunResult name={jobName(setPause.variables.job)} error={setPause.error} />
      )}
      {jobs ? (
        <DataTable caption="Jobs" columns={columns} rows={jobs} rowKey={({ job }) => job} />
      ) : (
        <Card>
          {error ? (
            <ErrorState error={error} onRetry={() => void refetch()} />
          ) : (
            <LoadingState label="jobs" rows={8} />
          )}
        </Card>
      )}
      {canChange && jobs && (
        <RunForDaysCard
          jobs={jobs.filter(({ inputs }) => inputs.length > 0)}
          busy={start.isPending}
          onRun={(job, days) => start.mutate({ job, days })}
        />
      )}
      <RunList onRunAgain={canChange && !start.isPending ? run : undefined} />
      {pausing && <PauseDialog job={pausing} onClose={() => setPausing(null)} />}
    </PageContainer>
  );
}

function Schedule({ job, now }: { job: Job; now: Date }) {
  if (!job.scheduled) {
    return (
      <span className="text-muted">
        {job.startsByButton ? 'Switched off' : 'Starts with an upload'}
      </span>
    );
  }
  if (job.pause) {
    return (
      <span className="grid justify-items-start gap-1">
        <Badge tone="warning">Paused</Badge>
        <span className="text-note break-words text-muted">
          Since {formatIstMoment(job.pause.since, now)}: {job.pause.reason}
        </span>
      </span>
    );
  }
  return (
    <>
      Active
      <span className="block text-note text-muted">
        {job.nextAt ? `Next check ${formatIstMoment(job.nextAt, now)}` : 'Working now'}
      </span>
    </>
  );
}

function LastRun({ job: { job, lastRun }, now }: { job: Job; now: Date }) {
  if (!lastRun) {
    return (
      <span className="text-muted">
        {job === 'CLOSING_ESTIMATE' ? 'Keeps no list of runs' : 'Never'}
      </span>
    );
  }
  return (
    <span className="grid justify-items-start gap-1">
      <RunBadge status={lastRun.status} />
      <span className="text-note text-muted">{formatIstMoment(lastRun.startedAt, now)}</span>
    </span>
  );
}

interface ControlsProps {
  job: Job;
  busy: boolean;
  onRun: () => void;
  onPause: () => void;
  onResume: () => void;
}

function Controls({ job, busy, onRun, onPause, onResume }: ControlsProps) {
  const name = jobName(job.job);
  if (!job.startsByButton) return <span className="text-muted">On the server</span>;
  return (
    <span className="flex flex-wrap gap-2">
      <Button
        variant="secondary"
        icon={Play}
        disabled={busy || job.lastRun?.status === 'RUNNING'}
        aria-label={`Run now: ${name}`}
        onClick={onRun}
      >
        Run now
      </Button>
      {job.canPause && (
        <Button
          variant="quiet"
          icon={job.pause ? Play : Pause}
          disabled={busy}
          aria-label={`${job.pause ? 'Resume' : 'Pause'}: ${name}`}
          onClick={job.pause ? onResume : onPause}
        >
          {job.pause ? 'Resume' : 'Pause'}
        </Button>
      )}
    </span>
  );
}
