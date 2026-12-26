import { Link } from 'react-router';
import { Badge } from '@/components/Badge';
import { Card } from '@/components/Card';
import { DataTable, type Column } from '@/components/DataTable';
import { Notice } from '@/components/Notice';
import { PageContainer } from '@/components/Page';
import { Pagination } from '@/components/Pagination';
import { ErrorState } from '@/components/PanelState';
import { LoadingState } from '@/components/Skeleton';
import { performancePath } from '@/features/funds/describe-fund';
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
import { describeMissing, PAST_PERFORMANCE, warningTexts } from './describe-performance';
import type { ComparedPlan, ReturnPeriod } from './performance-data';
import { ReturnValue } from '@/components/ReturnValue';
import { useComparedPerformance } from './use-performance';

interface Row extends PlanRow {
  returns: ComparedPlan | undefined;
}

/** Returns of many funds up to one date. Growth options only, because others cannot be compared by NAV. */
export function PerformancePage({ title, purpose }: { title: string; purpose: string }) {
  const categories = useCategories();
  // Unlike funds are not mixed unless the reader asks for it.
  const { search, change } = usePlanSearch(categories.data?.[0]?.code ?? ALL_CATEGORIES);

  return (
    <PageContainer title={title} purpose={purpose}>
      <PlanFilters search={search} onChange={change}>
        Growth options only. Payout data for IDCW options is not available, so their returns cannot
        be compared.
      </PlanFilters>
      {categories.isPending ? (
        <Card>
          <LoadingState label="returns" rows={8} />
        </Card>
      ) : (
        <Results search={search} onChange={change} />
      )}
    </PageContainer>
  );
}

function Results({ search, onChange }: { search: ExplorerSearch; onChange: ChangeParam }) {
  const funds = useFunds(search);
  const listIsCurrent = funds.data !== undefined && !funds.isPlaceholderData;
  const plans = toPlanRows(funds.data);
  const compared = useComparedPerformance(
    listIsCurrent ? plans.map(({ schemeCode }) => schemeCode) : [],
  );

  const error = funds.error ?? compared.error;
  const isLoading =
    !listIsCurrent || (plans.length > 0 && (!compared.data || compared.isPlaceholderData));
  if (isLoading) {
    return (
      <Card>
        {error ? (
          <ErrorState
            error={error}
            onRetry={() => void (funds.error ? funds.refetch() : compared.refetch())}
          />
        ) : (
          <LoadingState label="returns" rows={8} />
        )}
      </Card>
    );
  }
  if (plans.length === 0) {
    return (
      <Card>
        <NoPlans
          search={search}
          total={funds.data.total}
          onChange={onChange}
          whenNoData="Returns appear here once FundPulse has permission to show an official list of schemes and their NAVs."
        />
      </Card>
    );
  }

  const { data } = compared;
  const byCode = new Map(data?.plans.map((plan) => [plan.schemeCode, plan]));
  const rows = plans.map((plan) => ({ ...plan, returns: byCode.get(plan.schemeCode) }));
  const sources = [...new Set([...funds.data.sources, ...(data?.sources ?? [])])];
  return (
    <div className="grid grid-cols-1 gap-4.5">
      {error && (
        <Notice tone="warning" live title="The returns could not be refreshed">
          They may be out of date.
        </Notice>
      )}
      <div className="flex flex-wrap items-center gap-x-3 gap-y-1.5">
        <p role="status" className="font-semibold">
          {data?.endDate ? `Returns up to ${formatDay(data.endDate)}` : 'No returns are available'}
        </p>
        {(funds.data.demo || data?.demo) && <Badge tone="gold">Demo data, not real returns</Badge>}
        <p className="text-note text-muted">Sorted by name, not by return. {sources.join('. ')}</p>
      </div>
      {data && data.warnings.length > 0 && (
        <Notice tone="warning" title="These returns are not like for like">
          <ul>
            {data.warnings.map((warning) => (
              <li key={warning}>{warningTexts[warning]}</li>
            ))}
          </ul>
        </Notice>
      )}
      <DataTable
        caption="Returns by fund"
        columns={columns}
        rows={rows}
        rowKey={({ schemeCode }) => schemeCode}
      />
      <Pagination
        page={search.page}
        size={search.size}
        total={funds.data.total}
        sizes={PLAN_LIST_SIZES}
        onPageChange={(page) => onChange('page', String(page))}
        onSizeChange={(size) => onChange('size', String(size))}
      />
      <p className="max-w-[92ch] text-note text-muted">
        {PAST_PERFORMANCE} Benchmark returns are not shown, because FundPulse has no licence for
        index data.
      </p>
    </div>
  );
}

const shownPeriods: readonly { period: ReturnPeriod; header: string }[] = [
  { period: '1W', header: '1W' },
  { period: '1M', header: '1M' },
  { period: '3M', header: '3M' },
  { period: '6M', header: '6M' },
  { period: '1Y', header: '1Y' },
  { period: '3Y', header: '3Y, per year' },
  { period: '5Y', header: '5Y, per year' },
  { period: '10Y', header: '10Y, per year' },
];

const columns: Column<Row>[] = [
  {
    id: 'fund',
    header: 'Fund',
    cell: ({ schemeCode, fundName, amcName }) => (
      <>
        <Link to={performancePath(schemeCode)} className="hover:underline">
          {fundName}
        </Link>
        <span className="block text-note font-medium text-muted">
          {amcName}, {schemeCode}
        </span>
      </>
    ),
  },
  ...shownPeriods.map(({ period, header }): Column<Row> => ({
    id: period,
    header,
    numeric: true,
    cell: ({ returns }) => <ReturnCell plan={returns} period={period} />,
  })),
];

function ReturnCell({ plan, period }: { plan: ComparedPlan | undefined; period: ReturnPeriod }) {
  const result = plan?.periods.find((item) => item.period === period);
  const percent = result?.annualisedPercent ?? result?.returnPercent;
  if (!result?.start || !percent) {
    return (
      <span className="text-note text-muted">
        {result ? describeMissing(result, null) : 'Not available'}
      </span>
    );
  }
  return (
    <>
      <ReturnValue percent={percent} />
      <span className="block text-note whitespace-nowrap text-muted">
        from {formatDay(result.start.navDate)}
      </span>
      {result.largeChange && <Badge tone="warning">Large change</Badge>}
    </>
  );
}
