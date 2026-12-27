import { useState } from 'react';
import { Link } from 'react-router';
import { Badge } from '@/components/Badge';
import { Card, EstimateCard } from '@/components/Card';
import { DataTable, type Column } from '@/components/DataTable';
import { Notice } from '@/components/Notice';
import { PageContainer } from '@/components/Page';
import { Pagination } from '@/components/Pagination';
import { ErrorState } from '@/components/PanelState';
import { ReturnValue } from '@/components/ReturnValue';
import { LoadingState } from '@/components/Skeleton';
import { estimatePath } from '@/features/funds/describe-fund';
import type { ExplorerSearch } from '@/features/funds/explorer-search';
import { NoPlans } from '@/features/funds/NoPlans';
import { PlanFilters } from '@/features/funds/PlanFilters';
import { useFunds } from '@/features/funds/use-funds';
import {
  ALL_CATEGORIES,
  PLAN_LIST_SIZES,
  toPlanRows,
  usePlanSearch,
  type ChangeParam,
  type PlanRow,
} from '@/features/funds/use-plan-search';
import {
  formatDay,
  formatIstDate,
  formatIstTime,
  formatRupees,
  formatCoverage,
} from '@/lib/format';
import { unavailableTexts, withheldTexts } from './describe-estimate';
import type { EstimateBasis, FundEstimate } from './estimate-data';
import { EstimateStatus } from './EstimateStatus';
import { Est } from './IndicativeNavValue';
import { PauseButton } from './PauseButton';
import { useEstimates } from './use-estimates';

interface Row extends PlanRow {
  estimate: FundEstimate | undefined;
}

/** The latest estimates of many funds. One Growth plan of each, because all plans of a fund share the movement. */
export function TrackerPage({ title, purpose }: { title: string; purpose: string }) {
  const { search, change } = usePlanSearch(ALL_CATEGORIES);
  return (
    <PageContainer title={title} purpose={purpose}>
      <PlanFilters search={search} onChange={change}>
        One Growth option of each fund. All plans of a fund have the same estimated movement, and
        the plan changes only the values in rupees.
      </PlanFilters>
      <Results search={search} onChange={change} />
    </PageContainer>
  );
}

function Results({ search, onChange }: { search: ExplorerSearch; onChange: ChangeParam }) {
  const [paused, setPaused] = useState(false);
  const funds = useFunds(search);
  const listIsCurrent = funds.data !== undefined && !funds.isPlaceholderData;
  const plans = toPlanRows(funds.data);
  const { data, isPlaceholderData, refetch, ...estimates } = useEstimates(
    listIsCurrent ? plans.map(({ schemeCode }) => schemeCode) : [],
    { refreshes: !paused },
  );

  const error = funds.error ?? estimates.error;
  if (!listIsCurrent || (plans.length > 0 && (!data || isPlaceholderData))) {
    return (
      <Card>
        {error ? (
          <ErrorState
            error={error}
            onRetry={() => void (funds.error ? funds.refetch() : refetch())}
          />
        ) : (
          <LoadingState label="estimates" rows={8} />
        )}
      </Card>
    );
  }
  if (plans.length === 0 || !data) {
    return (
      <Card>
        <NoPlans
          search={search}
          total={funds.data.total}
          onChange={onChange}
          whenNoData="Estimates appear here once FundPulse has permission to use a list of schemes, their portfolios and stock prices."
        />
      </Card>
    );
  }

  const byCode = new Map(data.estimates.map((estimate) => [estimate.schemeCode, estimate]));
  const newest = data.estimates
    .flatMap((estimate) => ('basis' in estimate ? estimate.basis : []))
    .reduce<EstimateBasis | null>(
      (latest, basis) => (latest && latest.valuationAt >= basis.valuationAt ? latest : basis),
      null,
    );
  const sources = [...new Set([...funds.data.sources, ...data.sources])];
  return (
    <div className="grid grid-cols-1 gap-4.5">
      {error && (
        <Notice tone="warning" live title="The estimates could not be refreshed">
          They may be out of date.
        </Notice>
      )}
      <EstimateCard
        tone={newest?.freshness === 'STALE' ? 'stale' : newest ? 'current' : 'withheld'}
      >
        <div className="grid gap-3">
          <div className="flex flex-wrap items-center gap-2">
            <Badge tone="gold">
              {funds.data.demo || data.demo
                ? 'Demo data, not real estimates'
                : data.unverified
                  ? 'Estimates, accuracy not checked'
                  : 'Estimates'}
            </Badge>
            <p role="status" className="font-semibold">
              {newest
                ? `Prices up to ${formatIstTime(newest.valuationAt)}, ${formatIstDate(newest.valuationAt)}`
                : 'No fund in this list has an estimate'}
            </p>
          </div>
          {newest && (
            <p className="text-note text-muted">
              Calculated {formatIstDate(newest.calculatedAt)}, {formatIstTime(newest.calculatedAt)}.
              {newest.priceDelayMinutes > 0 &&
                ` The price source is ${newest.priceDelayMinutes} minutes behind.`}{' '}
              This page checks for new estimates every minute.
            </p>
          )}
          <PauseButton paused={paused} onChange={setPaused} />
        </div>
      </EstimateCard>
      <DataTable
        caption="Estimates by fund"
        columns={columns}
        rows={plans.map((plan) => ({ ...plan, estimate: byCode.get(plan.schemeCode) }))}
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
        Sorted by name, not by movement. {sources.join('. ')}
      </p>
    </div>
  );
}

const columns: Column<Row>[] = [
  {
    id: 'fund',
    header: 'Fund',
    cell: ({ schemeCode, fundName, amcName }) => (
      <>
        <Link to={estimatePath(schemeCode)} className="hover:underline">
          {fundName}
        </Link>
        <span className="block text-note font-medium text-muted">
          {amcName}, {schemeCode}
        </span>
      </>
    ),
  },
  {
    id: 'official',
    header: 'Official NAV used',
    numeric: true,
    cell: ({ estimate }) =>
      estimate && 'rupees' in estimate && estimate.rupees ? (
        <>
          ₹{estimate.rupees.officialNav}
          <span className="block text-note whitespace-nowrap text-muted">
            for {formatDay(estimate.rupees.officialNavDate)}
          </span>
        </>
      ) : (
        <span className="text-muted">None</span>
      ),
  },
  {
    id: 'movement',
    header: 'Estimated movement',
    numeric: true,
    cell: ({ estimate }) => estimate && <Movement estimate={estimate} />,
  },
  {
    id: 'value',
    header: 'Indicative NAV',
    numeric: true,
    cell: ({ estimate }) => {
      if (!estimate || !('rupees' in estimate)) return <span className="text-muted">None</span>;
      return estimate.rupees ? (
        <span className="whitespace-nowrap">
          <span className="font-semibold">{formatRupees(estimate.rupees.estimate)}</span> <Est />
        </span>
      ) : (
        <span className="text-note text-muted">Percentage only</span>
      );
    },
  },
  {
    id: 'coverage',
    header: 'Coverage',
    numeric: true,
    cell: ({ estimate }) =>
      estimate &&
      'basis' in estimate &&
      estimate.basis.coveragePercent &&
      formatCoverage(estimate.basis.coveragePercent),
  },
  {
    id: 'portfolio',
    header: 'Portfolio',
    cell: ({ estimate }) =>
      estimate &&
      'basis' in estimate &&
      estimate.basis.portfolioDate &&
      formatDay(estimate.basis.portfolioDate),
  },
  {
    id: 'status',
    header: 'Status',
    cell: ({ estimate }) => estimate && <EstimateStatus estimate={estimate} />,
  },
];

function Movement({ estimate }: { estimate: FundEstimate }) {
  if (estimate.status === 'WITHHELD') {
    return <span className="text-note">{withheldTexts[estimate.reason].short}</span>;
  }
  if (estimate.status === 'UNAVAILABLE') {
    return <span className="text-note">{unavailableTexts[estimate.reason].short}</span>;
  }
  return (
    <>
      <span className="whitespace-nowrap">
        <ReturnValue percent={estimate.changePercent} /> <Est />
      </span>
      <span className="block text-note whitespace-nowrap text-muted">
        at {formatIstTime(estimate.basis.valuationAt)}, {formatDay(estimate.basis.tradeDate)}
      </span>
    </>
  );
}
