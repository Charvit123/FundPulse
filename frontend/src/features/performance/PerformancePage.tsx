import { Link, useSearchParams } from 'react-router';
import { Badge } from '@/components/Badge';
import { Button } from '@/components/Button';
import { Card } from '@/components/Card';
import { DataTable, type Column } from '@/components/DataTable';
import { SelectField } from '@/components/Field';
import { Notice } from '@/components/Notice';
import { PageContainer } from '@/components/Page';
import { Pagination } from '@/components/Pagination';
import { EmptyState, ErrorState, UnavailableState } from '@/components/PanelState';
import { LoadingState } from '@/components/Skeleton';
import { performancePath } from '@/features/funds/describe-fund';
import { noFilters, planChoices, type ExplorerSearch } from '@/features/funds/explorer-search';
import { toOptions } from '@/features/funds/filter-options';
import { useAmcs, useCategories, useFunds } from '@/features/funds/use-funds';
import { formatDay } from '@/lib/format';
import { describeMissing, PAST_PERFORMANCE, warningTexts } from './describe-performance';
import type { ComparedPlan, ReturnPeriod } from './performance-data';
import { ReturnValue } from './ReturnValue';
import { useComparedPerformance } from './use-performance';

const ALL = 'all';
const PAGE_SIZES = [25, 50] as const;

interface Row {
  schemeCode: string;
  fundName: string;
  amcName: string;
  returns: ComparedPlan | undefined;
}

/** Returns of many funds up to one date. Growth options only, because others cannot be compared by NAV. */
export function PerformancePage({ title, purpose }: { title: string; purpose: string }) {
  const [params, setParams] = useSearchParams();
  const categories = useCategories();
  const amcs = useAmcs();

  const code = (name: string) => {
    const value = params.get(name) ?? '';
    return /^[a-z0-9-]{1,60}$/.test(value) ? value : '';
  };
  // Unlike funds are not mixed unless the reader asks for it.
  const category = code('category') || categories.data?.[0]?.code || ALL;
  const page = /^[1-9]\d{0,4}$/.test(params.get('page') ?? '') ? Number(params.get('page')) : 1;
  const search: ExplorerSearch = {
    ...noFilters,
    category: category === ALL ? '' : category,
    amc: code('amc'),
    plan: params.get('plan') === 'regular' ? 'regular' : 'direct',
    option: 'growth',
    sort: 'name',
    direction: 'ascending',
    page,
    size: PAGE_SIZES.find((size) => String(size) === params.get('size')) ?? PAGE_SIZES[0],
  };
  const change = (name: string, value: string) => {
    const next = new URLSearchParams(params);
    if (value) next.set(name, value);
    else next.delete(name);
    if (name !== 'page') next.delete('page');
    setParams(next, { preventScrollReset: name !== 'page' });
  };

  return (
    <PageContainer title={title} purpose={purpose}>
      <Card>
        <div className="grid gap-3 tablet:grid-cols-3">
          <SelectField
            label="Category"
            hint={categories.isError ? 'The list could not be loaded' : undefined}
            value={category}
            onChange={(event) => change('category', event.target.value)}
            options={[
              ...toOptions(search.category, categories.data),
              { value: ALL, label: 'All categories' },
            ]}
          />
          <SelectField
            label="AMC"
            hint={amcs.isError ? 'The list could not be loaded' : undefined}
            value={search.amc}
            onChange={(event) => change('amc', event.target.value)}
            options={[{ value: '', label: 'All AMCs' }, ...toOptions(search.amc, amcs.data)]}
          />
          <SelectField
            label="Plan"
            value={search.plan}
            onChange={(event) => change('plan', event.target.value)}
            options={planChoices}
          />
        </div>
        <p className="mt-3 text-note text-muted">
          Growth options only. Payout data for IDCW options is not available, so their returns
          cannot be compared.
        </p>
      </Card>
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

function Results({
  search,
  onChange,
}: {
  search: ExplorerSearch;
  onChange: (name: string, value: string) => void;
}) {
  const funds = useFunds(search);
  const listIsCurrent = funds.data !== undefined && !funds.isPlaceholderData;
  const plans =
    funds.data?.funds.flatMap((fund) =>
      fund.plans.map(({ schemeCode }) => ({
        schemeCode,
        fundName: fund.name,
        amcName: fund.amcName,
      })),
    ) ?? [];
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
        <NoFunds search={search} total={funds.data.total} onChange={onChange} />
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
        sizes={PAGE_SIZES}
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

function NoFunds({
  search,
  total,
  onChange,
}: {
  search: ExplorerSearch;
  total: number;
  onChange: (name: string, value: string) => void;
}) {
  if (total > 0) {
    return (
      <EmptyState
        title="This page of the list does not exist"
        action={
          <Button variant="secondary" onClick={() => onChange('page', '')}>
            Go to the first page
          </Button>
        }
      />
    );
  }
  if (search.category || search.amc) {
    return (
      <EmptyState
        title="No Growth plans match these filters"
        description="Choose another category, AMC or plan."
      />
    );
  }
  return (
    <UnavailableState
      title="No fund data is available yet"
      description="Returns appear here once FundPulse has permission to show an official list of schemes and their NAVs."
    />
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
