import { CircleCheck, RotateCw } from 'lucide-react';
import type { ReactNode } from 'react';
import { Badge } from '@/components/Badge';
import { Button } from '@/components/Button';
import { Card, CardHeader } from '@/components/Card';
import { DataTable, type Column } from '@/components/DataTable';
import { Notice } from '@/components/Notice';
import { PageContainer } from '@/components/Page';
import { ErrorState } from '@/components/PanelState';
import { LoadingState } from '@/components/Skeleton';
import { formatDay, formatIstMoment } from '@/lib/format';
import type { Feed, JobSummary, Metrics, Overview } from './admin-data';
import {
  areaName,
  formatCount,
  formatDuration,
  formatMegabytes,
  jobName,
  problemText,
  rejectionText,
} from './describe-operations';
import { Facts, Share } from './Facts';
import { useMetrics, useOverview } from './use-admin';

export function OverviewPage() {
  const overview = useOverview();
  const metrics = useMetrics();
  const refresh = () => void Promise.all([overview.refetch(), metrics.refetch()]);
  const { data } = overview;

  return (
    <PageContainer
      title="Operations overview"
      purpose={
        data
          ? `What needs attention, and how fresh and complete the data is. Checked at ${formatIstMoment(data.checkedAt, data.checkedAt)}.`
          : 'What needs attention, and how fresh and complete the data is.'
      }
      actions={
        <Button
          variant="secondary"
          icon={RotateCw}
          disabled={overview.isFetching || metrics.isFetching}
          onClick={refresh}
        >
          Check again
        </Button>
      }
    >
      {overview.error && (
        <Card>
          <ErrorState error={overview.error} onRetry={refresh} />
        </Card>
      )}
      {data ? (
        <>
          {data.demo && (
            <Notice title="Invented data">
              The price source in use is a simulation. These figures say nothing about a real feed.
            </Notice>
          )}
          <Problems problems={data.problems} />
          <div className="grid gap-4.5 desktop:grid-cols-2">
            <PricesCard overview={data} />
            <NavsCard overview={data} />
            <PortfoliosCard overview={data} />
            <EstimatesCard overview={data} />
          </div>
        </>
      ) : (
        !overview.error && (
          <Card>
            <LoadingState label="overview" rows={8} />
          </Card>
        )
      )}
      {metrics.data ? (
        <MetricsCards metrics={metrics.data} now={new Date(metrics.dataUpdatedAt)} />
      ) : (
        <Card>
          {metrics.error ? (
            <ErrorState error={metrics.error} onRetry={() => void metrics.refetch()} />
          ) : (
            <LoadingState label="metrics" />
          )}
        </Card>
      )}
    </PageContainer>
  );
}

function Problems({ problems }: Pick<Overview, 'problems'>) {
  if (problems.length === 0) {
    return (
      <Card>
        <p className="flex items-center gap-2 font-bold">
          <CircleCheck className="size-5 shrink-0 text-gain" aria-hidden />
          Nothing needs attention.
        </p>
      </Card>
    );
  }
  return (
    <Notice
      title={
        problems.length === 1
          ? '1 thing needs attention'
          : `${problems.length} things need attention`
      }
      tone="warning"
    >
      <ul className="mt-1.5 grid gap-1.5">
        {problems.map(({ area, code }) => (
          <li key={`${area} ${code}`}>
            <span className="font-bold">{areaName(area)}:</span> {problemText(code)}
          </li>
        ))}
      </ul>
    </Notice>
  );
}

const moment = (instant: Date | null, now: Date): ReactNode =>
  instant && formatIstMoment(instant, now);
const day = (value: string | null): ReactNode => value && formatDay(value);

function sourceFacts({ provider, rightsEndOn }: Feed) {
  return [
    ['Source', provider ?? 'None'],
    ['Rights end on', rightsEndOn ? formatDay(rightsEndOn) : provider ? 'No end recorded' : null],
  ] as const;
}

const pausedBadge = ({ pause }: Feed) => pause && <Badge tone="warning">Paused</Badge>;

function PricesCard({ overview: { prices, checkedAt } }: { overview: Overview }) {
  const { state } = prices;
  return (
    <Card>
      <CardHeader title="Stock prices" aside={pausedBadge(prices)} />
      {state && (
        <Share
          label="Stocks with a current price"
          part={state.listed - state.neverPriced - state.stale}
          total={state.listed}
          unit="stocks"
        />
      )}
      <Facts
        facts={[
          ['Newest price time', moment(state?.pricesAsOf ?? null, checkedAt)],
          ['Received', moment(state?.receivedAt ?? null, checkedAt)],
          ['Last end-of-day prices', day(state?.latestDailyDate ?? null)],
          ['Holidays known until', day(prices.holidaysKnownUntil)],
          ['Stocks with an old price', state && formatCount(state.stale)],
          ['Stocks without an ISIN', state && formatCount(state.withoutIsin)],
          ...sourceFacts(prices),
        ]}
      />
    </Card>
  );
}

function NavsCard({ overview: { navs, checkedAt } }: { overview: Overview }) {
  return (
    <Card>
      <CardHeader title="Official NAVs" aside={pausedBadge(navs)} />
      <Share
        label="Plans with the expected NAV"
        part={navs.upToDate}
        total={navs.plans}
        unit="plans"
      />
      <Facts
        facts={[
          ['Expected NAV date', day(navs.expectedDate)],
          ['Newest NAV date', day(navs.latestDate)],
          ['Last new NAV received', moment(navs.lastReceivedAt, checkedAt)],
          ['Plans with an older NAV', formatCount(navs.behind)],
          ['Plans without any NAV', formatCount(navs.withoutNav)],
          ...sourceFacts(navs),
        ]}
      />
    </Card>
  );
}

function PortfoliosCard({ overview: { portfolios, checkedAt } }: { overview: Overview }) {
  return (
    <Card>
      <CardHeader title="Portfolios" />
      <Share
        label="Funds with a current portfolio"
        part={portfolios.current}
        total={portfolios.schemes}
        unit="funds"
      />
      <Facts
        facts={[
          ['Newest portfolio date', day(portfolios.latestAsOf)],
          ['Last new portfolio received', moment(portfolios.lastReceivedAt, checkedAt)],
          ['Funds with an old portfolio', formatCount(portfolios.overdue)],
          ['Funds without a portfolio', formatCount(portfolios.withoutAny)],
          ['Fund houses set up', formatCount(portfolios.sources)],
        ]}
      />
    </Card>
  );
}

const percent = (fraction: number | null): ReactNode =>
  fraction === null ? null : `${Math.floor(fraction * 100)}%`;

function EstimatesCard({ overview: { estimates, checkedAt } }: { overview: Overview }) {
  const withheld = estimates.withheld.reduce((sum, { count }) => sum + count, 0);
  return (
    <Card>
      <CardHeader
        title="Indicative NAV estimates"
        aside={!estimates.released && <Badge>Not released for real data</Badge>}
      />
      <Share
        label="Funds with an estimate"
        part={estimates.shown}
        total={estimates.shown + withheld}
        unit="funds"
      />
      <Facts
        facts={[
          ['Newest price time used', moment(estimates.valuationAt, checkedAt)],
          ['Method', estimates.method],
          ['Lowest price coverage', percent(estimates.lowestCoverage)],
          ['Median price coverage', percent(estimates.medianCoverage)],
          ['Approved categories', formatCount(estimates.approvedCategories)],
        ]}
      />
      {withheld > 0 && (
        <ul
          className="mt-4 grid gap-1 border-t border-line pt-3"
          aria-label="Funds without an estimate"
        >
          {estimates.withheld.map(({ reason, count }) => (
            <li key={reason} className="flex justify-between gap-3">
              <span className="text-muted">{rejectionText(reason)}</span>
              <span className="font-semibold">{formatCount(count)}</span>
            </li>
          ))}
        </ul>
      )}
    </Card>
  );
}

const jobColumns: readonly Column<JobSummary>[] = [
  { id: 'job', header: 'Job', cell: ({ job }) => jobName(job) },
  { id: 'runs', header: 'Runs', numeric: true, cell: ({ runs }) => formatCount(runs) },
  { id: 'partial', header: 'Partly', numeric: true, cell: ({ partial }) => formatCount(partial) },
  { id: 'failed', header: 'Failed', numeric: true, cell: ({ failed }) => formatCount(failed) },
  {
    id: 'average',
    header: 'Average time',
    numeric: true,
    cell: ({ averageMillis }) => averageMillis !== null && formatDuration(averageMillis),
  },
];

function MetricsCards({ metrics, now }: { metrics: Metrics; now: Date }) {
  const { requests } = metrics;
  const duration = (millis: number | null) => millis !== null && formatDuration(millis);
  return (
    <>
      <Card>
        <CardHeader
          title="Application"
          description={`This server since its start, ${formatIstMoment(metrics.startedAt, now)}.`}
        />
        <Facts
          wide
          facts={[
            ['Requests', formatCount(requests.total)],
            ['Refused requests (4xx)', formatCount(requests.clientErrors)],
            ['Server errors (5xx)', formatCount(requests.serverErrors)],
            ['Average answer time', duration(requests.averageMillis) || null],
            ['Slowest recent answer', duration(requests.slowestMillis) || null],
            [
              'Memory in use',
              `${formatMegabytes(metrics.memoryUsedBytes)} of ${formatMegabytes(metrics.memoryMaxBytes)}`,
            ],
            [
              'Database connections in use',
              metrics.databaseConnections === null
                ? null
                : `${metrics.databaseConnections} of ${metrics.databaseConnectionsMax ?? 'unknown'}`,
            ],
            ['Database size', formatMegabytes(metrics.databaseBytes)],
          ]}
        />
      </Card>
      <section className="grid gap-3">
        <h2 className="font-serif text-title font-semibold tracking-tight">
          Job runs of the last 24 hours
        </h2>
        {metrics.jobs.length > 0 ? (
          <DataTable
            caption="Job runs of the last 24 hours"
            columns={jobColumns}
            rows={metrics.jobs}
            rowKey={({ job }) => job}
          />
        ) : (
          <Card>
            <p className="text-muted">No job ran in the last 24 hours.</p>
          </Card>
        )}
      </section>
    </>
  );
}
