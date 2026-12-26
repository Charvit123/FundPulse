import { Link, useSearchParams } from 'react-router';
import { Badge } from '@/components/Badge';
import { Card } from '@/components/Card';
import { ChoiceBar } from '@/components/ChoiceBar';
import { DataTable, type Column } from '@/components/DataTable';
import { Notice } from '@/components/Notice';
import { PageContainer } from '@/components/Page';
import { Pagination } from '@/components/Pagination';
import { ErrorState } from '@/components/PanelState';
import { LoadingState } from '@/components/Skeleton';
import { returnReasons } from '@/features/comparison/describe-comparison';
import { riskPath } from '@/features/funds/describe-fund';
import type { ExplorerSearch } from '@/features/funds/explorer-search';
import { NoPlans } from '@/features/funds/NoPlans';
import { PlanFilters } from '@/features/funds/PlanFilters';
import { useCategories, useFunds } from '@/features/funds/use-funds';
import {
  ALL_CATEGORIES,
  PLAN_LIST_SIZES,
  toPlanRows,
  usePlanSearch,
  type ChangeParam,
  type PlanRow,
} from '@/features/funds/use-plan-search';
import { formatDay } from '@/lib/format';
import {
  formatMetric,
  joinNames,
  nameInSentence,
  metricTexts,
  noMetricTexts,
  riskPeriodChoices,
  riskWarningTexts,
} from './describe-risk';
import {
  RISK_METRICS,
  RISK_PERIODS,
  type ComparedRisk,
  type PlanRisk,
  type RiskMetric,
  type RiskPeriod,
} from './risk-data';
import { RiskAssumptions } from './RiskAssumptions';
import { useComparedRisk } from './use-risk';

interface Row extends PlanRow {
  risk: PlanRisk | undefined;
}

/** Shown for every period, because official NAVs are enough for them. */
const ALWAYS: readonly RiskMetric[] = ['STANDARD_DEVIATION', 'MAXIMUM_DRAWDOWN'];

/** Risk figures of the funds of one category over the same weeks. There is no order by risk and no score. */
export function RiskPage({ title, purpose }: { title: string; purpose: string }) {
  const [params] = useSearchParams();
  const categories = useCategories();
  // Unlike funds are not mixed unless the reader asks for it.
  const { search, change } = usePlanSearch(categories.data?.[0]?.code ?? ALL_CATEGORIES);
  const period = RISK_PERIODS.find((value) => value === params.get('period')) ?? '3Y';
  return (
    <PageContainer title={title} purpose={purpose}>
      <PlanFilters search={search} onChange={change}>
        Growth options only. Payout data for IDCW options is not available, so changes of their NAV
        would look like losses.
      </PlanFilters>
      <div className="flex">
        <ChoiceBar
          label="Period of the risk figures"
          choices={riskPeriodChoices}
          value={period}
          onChange={(next) => change('period', next)}
        />
      </div>
      {categories.isPending ? (
        <Card>
          <LoadingState label="risk figures" rows={8} />
        </Card>
      ) : (
        <Results search={search} period={period} onChange={change} />
      )}
    </PageContainer>
  );
}

interface ResultsProps {
  search: ExplorerSearch;
  period: RiskPeriod;
  onChange: ChangeParam;
}

function Results({ search, period, onChange }: ResultsProps) {
  const funds = useFunds(search);
  const listIsCurrent = funds.data !== undefined && !funds.isPlaceholderData;
  const plans = toPlanRows(funds.data);
  const compared = useComparedRisk(
    listIsCurrent ? plans.map(({ schemeCode }) => schemeCode) : [],
    period,
  );

  const error = funds.error ?? compared.error;
  if (!listIsCurrent || (plans.length > 0 && (!compared.data || compared.isPlaceholderData))) {
    return (
      <Card>
        {error ? (
          <ErrorState
            error={error}
            onRetry={() => void (funds.error ? funds.refetch() : compared.refetch())}
          />
        ) : (
          <LoadingState label="risk figures" rows={8} />
        )}
      </Card>
    );
  }
  if (plans.length === 0 || !compared.data) {
    return (
      <Card>
        <NoPlans
          search={search}
          total={funds.data.total}
          onChange={onChange}
          whenNoData="Risk figures appear here once FundPulse has permission to show an official list of schemes and their NAVs."
        />
      </Card>
    );
  }

  const { data } = compared;
  const byCode = new Map(data.plans.map((plan) => [plan.schemeCode, plan]));
  const rows = plans.map((plan) => ({ ...plan, risk: byCode.get(plan.schemeCode) }));
  const sources = [...new Set([...funds.data.sources, ...data.sources])];
  const shown = RISK_METRICS.filter(
    (metric) => ALWAYS.includes(metric) || data.plans.some((plan) => valueOf(plan, metric)?.value),
  );
  return (
    <div className="grid grid-cols-1 gap-4.5">
      {error && (
        <Notice tone="warning" live title="The risk figures could not be refreshed">
          They may be out of date.
        </Notice>
      )}
      <div className="flex flex-wrap items-center gap-x-3 gap-y-1.5">
        <p role="status" className="font-semibold">
          {describeDates(data)}
        </p>
        {(funds.data.demo || data.demo) && <Badge tone="gold">Demo data, not real figures</Badge>}
        <p className="text-note text-muted">Sorted by name, not by risk. {sources.join('. ')}</p>
      </div>
      {data.warnings.length > 0 && (
        <Notice tone="warning" title="Keep this in mind">
          <ul className="grid list-disc gap-0.5 pl-4.5">
            {data.warnings.map((warning) => (
              <li key={warning}>{riskWarningTexts[warning]}</li>
            ))}
          </ul>
        </Notice>
      )}
      <DataTable
        caption="Risk figures by fund"
        columns={columnsFor(shown)}
        rows={rows}
        rowKey={({ schemeCode }) => schemeCode}
      />
      <HiddenColumns shown={shown} plans={data.plans} />
      <Pagination
        page={search.page}
        size={search.size}
        total={funds.data.total}
        sizes={PLAN_LIST_SIZES}
        onPageChange={(page) => onChange('page', String(page))}
        onSizeChange={(size) => onChange('size', String(size))}
      />
      <RiskAssumptions riskFreeRate={data.riskFreeRate} />
    </div>
  );
}

const valueOf = (plan: PlanRisk | undefined, metric: RiskMetric) =>
  plan?.periods[0]?.metrics.find((item) => item.metric === metric);

/** All funds share the same weeks. */
function describeDates({ plans }: ComparedRisk): string {
  const period = plans.flatMap(({ periods }) => periods)[0];
  return period
    ? `Weeks from ${formatDay(period.startDate)} to ${formatDay(period.endDate)}`
    : 'No risk figures are available';
}

function columnsFor(metrics: readonly RiskMetric[]): Column<Row>[] {
  return [
    {
      id: 'fund',
      header: 'Fund',
      cell: ({ schemeCode, fundName, amcName, risk }) => (
        <>
          <Link to={riskPath(schemeCode)} className="hover:underline">
            {fundName}
          </Link>
          <span className="block text-note font-medium text-muted">
            {amcName}, {schemeCode}
          </span>
          {risk?.periods[0]?.largeChange && <Badge tone="warning">Large change</Badge>}
        </>
      ),
    },
    ...metrics.map((metric): Column<Row> => ({
      id: metric,
      header: metricTexts[metric].label,
      numeric: true,
      cell: ({ risk }) => <MetricCell plan={risk} metric={metric} />,
    })),
  ];
}

function MetricCell({ plan, metric }: { plan: PlanRisk | undefined; metric: RiskMetric }) {
  const result = valueOf(plan, metric);
  if (!result?.value) {
    return (
      <span className="text-note text-muted">
        {result?.unavailable
          ? noMetricTexts[result.unavailable]
          : returnReasons[plan?.unavailable ?? 'NO_NAV']}
      </span>
    );
  }
  const low = plan?.periods[0]?.drawdown?.lowDate;
  return (
    <>
      <span className="font-semibold whitespace-nowrap">{formatMetric(metric, result.value)}</span>
      <span className="block text-note text-muted">
        {metric === 'MAXIMUM_DRAWDOWN'
          ? low && `low on ${formatDay(low)}`
          : metricTexts[metric].unit}
      </span>
    </>
  );
}

/** One line on the metrics that no fund of the list has. */
function HiddenColumns({
  shown,
  plans,
}: {
  shown: readonly RiskMetric[];
  plans: readonly PlanRisk[];
}) {
  const hidden = RISK_METRICS.filter((metric) => !shown.includes(metric));
  if (hidden.length === 0) return null;
  const reasons = new Set(
    plans.flatMap((plan) => hidden.flatMap((metric) => valueOf(plan, metric)?.unavailable ?? [])),
  );
  return (
    <p className="max-w-[92ch] text-note text-muted">
      No fund here has a figure for {joinNames(hidden.map(nameInSentence))}.{' '}
      {reasons.size > 0 &&
        `Reasons: ${[...reasons].map((reason) => noMetricTexts[reason].toLowerCase()).join(', ')}.`}
    </p>
  );
}
