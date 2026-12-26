import { SearchX } from 'lucide-react';
import { useSearchParams } from 'react-router';
import { Badge } from '@/components/Badge';
import { Button } from '@/components/Button';
import { Card } from '@/components/Card';
import { DataTable, type Column } from '@/components/DataTable';
import { Notice } from '@/components/Notice';
import { PageContainer } from '@/components/Page';
import { Pagination } from '@/components/Pagination';
import { EmptyState, ErrorState, UnavailableState } from '@/components/PanelState';
import { LoadingState } from '@/components/Skeleton';
import { ExplorerFilters } from './ExplorerFilters';
import {
  hasFilters,
  noFilters,
  optionChoices,
  PAGE_SIZES,
  planChoices,
  readSearch,
  sortColumns,
  statusChoices,
  writeSearch,
  type ExplorerSearch,
} from './explorer-search';
import type { Fund, FundPlan } from './fund-data';
import { useAmcs, useFunds } from './use-funds';

const PLANS_SHOWN = 4;

const labelOf = (choices: readonly { value: string; label: string }[], value: string | null) =>
  choices.find((choice) => choice.value === value?.toLowerCase())?.label;

const columns: Column<Fund>[] = [
  { id: 'name', header: 'Fund', cell: (fund) => fund.name, sortable: true },
  { id: 'amc', header: 'AMC', cell: (fund) => fund.amcName, sortable: true },
  { id: 'category', header: 'Category', cell: (fund) => fund.categoryName, sortable: true },
  { id: 'plans', header: 'Plans and scheme codes', cell: (fund) => <Plans plans={fund.plans} /> },
  {
    id: 'status',
    header: 'Status',
    cell: ({ status }) =>
      status && (
        <Badge tone={status === 'ACTIVE' ? 'quiet' : 'outline'}>
          {labelOf(statusChoices, status)}
        </Badge>
      ),
  },
];

interface FundExplorerPageProps {
  title: string;
  purpose: string;
}

/** Search, filters, sorting and page are all in the address, so a list can be shared. */
export function FundExplorerPage({ title, purpose }: FundExplorerPageProps) {
  const [params, setParams] = useSearchParams();
  const search = readSearch(params);
  /** Any change other than the page itself leads back to the first page. */
  const change = (part: Partial<ExplorerSearch>) =>
    setParams(writeSearch({ ...search, page: 1, ...part }), { preventScrollReset: !part.page });

  return (
    <PageContainer title={title} purpose={purpose}>
      <Card>
        <ExplorerFilters filters={search} onChange={change} />
      </Card>
      <FundResults search={search} onChange={change} />
    </PageContainer>
  );
}

function FundResults({
  search,
  onChange,
}: {
  search: ExplorerSearch;
  onChange: (part: Partial<ExplorerSearch>) => void;
}) {
  const { data, error, isPlaceholderData, refetch } = useFunds(search);
  const amcs = useAmcs();

  if (!data || (error && isPlaceholderData)) {
    return (
      <Card>
        {error ? (
          <ErrorState error={error} onRetry={() => void refetch()} />
        ) : (
          <LoadingState label="fund list" rows={8} />
        )}
      </Card>
    );
  }

  if (data.total === 0 && !isPlaceholderData) {
    const nothingLoaded = !hasFilters(search) || amcs.data?.length === 0;
    return (
      <Card>
        {nothingLoaded ? (
          <UnavailableState
            title="No fund data is available yet"
            description="Funds appear here once FundPulse has permission to show an official list of schemes."
          />
        ) : (
          <EmptyState
            icon={SearchX}
            title="No funds match these filters"
            description="Remove a filter, or check the spelling. A scheme code or ISIN must be complete."
            action={
              <Button variant="secondary" onClick={() => onChange(noFilters)}>
                Clear all filters
              </Button>
            }
          />
        )}
      </Card>
    );
  }

  if (data.funds.length === 0 && !isPlaceholderData) {
    return (
      <Card>
        <EmptyState
          icon={SearchX}
          title="This page of the list does not exist"
          description={`The list has ${count(data.total)}.`}
          action={
            <Button variant="secondary" onClick={() => onChange({ page: 1 })}>
              Go to the first page
            </Button>
          }
        />
      </Card>
    );
  }

  return (
    <div className="grid gap-4.5" aria-busy={isPlaceholderData}>
      {error && (
        <Notice tone="warning" live title="The list could not be refreshed">
          It may be out of date.
        </Notice>
      )}
      <div className="flex flex-wrap items-center gap-x-3 gap-y-1.5">
        <p role="status" className="font-semibold">
          {isPlaceholderData ? 'Updating the list' : count(data.total)}
        </p>
        {data.demo && <Badge tone="gold">Demo data, not real funds</Badge>}
        <p className="text-note text-muted">{data.sources.join('. ')}</p>
      </div>
      <DataTable
        caption="Mutual funds"
        columns={columns}
        rows={data.funds}
        rowKey={(fund) => fund.plans.map((plan) => plan.schemeCode).join()}
        sort={{ columnId: search.sort, direction: search.direction }}
        onSortChange={({ columnId, direction }) =>
          onChange({ sort: sortColumns.find((column) => column === columnId), direction })
        }
      />
      <Pagination
        page={search.page}
        size={search.size}
        total={data.total}
        sizes={PAGE_SIZES}
        onPageChange={(page) => onChange({ page })}
        onSizeChange={(size) => onChange({ size })}
      />
    </div>
  );
}

function Plans({ plans }: { plans: readonly FundPlan[] }) {
  const more = plans.length - PLANS_SHOWN;
  return (
    <ul className="grid gap-0.5 text-note">
      {plans.slice(0, PLANS_SHOWN).map((plan) => (
        <li key={plan.schemeCode}>
          <span className="font-semibold">{plan.schemeCode}</span> {describePlan(plan)}
        </li>
      ))}
      {more > 0 && <li className="text-muted">and {more} more</li>}
    </ul>
  );
}

/** Uses the source's words for the option, because "Daily IDCW" and "Monthly IDCW" are different plans. */
function describePlan({ plan, option, optionText }: FundPlan): string {
  return (
    [labelOf(planChoices, plan), optionText ?? labelOf(optionChoices, option)]
      .filter(Boolean)
      .join(', ') || 'Plan and option not stated'
  );
}

const count = (total: number) =>
  `${total.toLocaleString('en-IN')} ${total === 1 ? 'fund' : 'funds'}`;
