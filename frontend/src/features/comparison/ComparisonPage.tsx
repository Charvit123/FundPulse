import { ArrowLeftRight } from 'lucide-react';
import { useMemo } from 'react';
import { useNavigate, useSearchParams } from 'react-router';
import { Badge } from '@/components/Badge';
import { Card } from '@/components/Card';
import { Notice } from '@/components/Notice';
import { PageContainer } from '@/components/Page';
import { EmptyState, ErrorState, UnavailableState } from '@/components/PanelState';
import { LoadingState } from '@/components/Skeleton';
import { describePlan } from '@/features/funds/describe-fund';
import { useAmcs, useFund } from '@/features/funds/use-funds';
import { ApiError } from '@/lib/api-client';
import { PAST_PERFORMANCE } from '@/features/performance/describe-performance';
import type { Comparison, ComparedFund } from './comparison-data';
import {
  codesOf,
  comparePath,
  MAX_FUNDS,
  readComparison,
  type GrowthPeriod,
  type Slots,
} from './comparison-search';
import { ComparisonTable } from './ComparisonTable';
import { warningTexts, type PlacedFund } from './describe-comparison';
import { FundPicker } from './FundPicker';
import { GrowthCard } from './GrowthCard';
import { OverlapCard } from './OverlapCard';
import { IndustryCard, TopHoldingsCard } from './PortfolioCards';
import { useComparison } from './use-comparison';

/** Two to five plans side by side. The funds and the period are in the address, so a comparison can be shared. */
export function ComparisonPage({ title, purpose }: { title: string; purpose: string }) {
  const [params] = useSearchParams();
  const navigate = useNavigate();
  const { slots, tooMany, period } = readComparison(params);
  const codes = codesOf(slots);
  const comparison = useComparison(codes);
  const { data, error, isPlaceholderData, refetch } = comparison;
  const single = useFund(codes[0] ?? '', { enabled: codes.length === 1 });

  const names = new Map(data?.funds.map((fund) => [fund.schemeCode, nameOf(fund, data.funds)]));
  if (single.data && codes[0]) names.set(codes[0], single.data.fund.name);

  const go = (next: Slots, nextPeriod: GrowthPeriod = period) =>
    void navigate(comparePath(next, nextPeriod), { preventScrollReset: true });

  return (
    <PageContainer
      title={title}
      purpose={purpose}
      actions={
        data?.demo && codes.length > 1 && <Badge tone="gold">Demo data, not real funds</Badge>
      }
    >
      <FundPicker slots={slots} names={names} onChange={(next) => go(next)} />
      {tooMany > 0 && (
        <Notice tone="warning" title={`Only the first ${MAX_FUNDS} funds of this link are shown`}>
          You can compare up to {MAX_FUNDS} funds at a time.
        </Notice>
      )}
      {codes.length < 2 ? (
        <TooFew count={codes.length} />
      ) : !data || (error && isPlaceholderData) ? (
        <Card>
          {error instanceof ApiError && error.status === 404 ? (
            <EmptyState
              icon={ArrowLeftRight}
              title="None of these funds is available"
              description="Check the scheme codes in the link, or remove the funds above and search for others."
            />
          ) : error ? (
            <ErrorState error={error} onRetry={() => void refetch()} />
          ) : (
            <LoadingState label="comparison" rows={8} />
          )}
        </Card>
      ) : (
        <Results
          data={data}
          slots={slots}
          period={period}
          isUpdating={isPlaceholderData}
          failed={error !== null}
          onPeriodChange={(next) => go(slots, next)}
        />
      )}
    </PageContainer>
  );
}

function TooFew({ count }: { count: number }) {
  const amcs = useAmcs();
  return (
    <Card>
      {amcs.data?.length === 0 ? (
        <UnavailableState
          title="No fund data is available yet"
          description="Funds can be compared once FundPulse has permission to show an official list of schemes."
        />
      ) : (
        <EmptyState
          icon={ArrowLeftRight}
          title={count === 0 ? 'Add two funds to compare them' : 'Add one more fund to compare'}
          description="Search above and choose a plan. Growth options of the same plan type compare best."
        />
      )}
    </Card>
  );
}

interface ResultsProps {
  data: Comparison;
  slots: Slots;
  period: GrowthPeriod;
  /** Still shows the earlier funds while others load. */
  isUpdating: boolean;
  failed: boolean;
  onPeriodChange: (period: GrowthPeriod) => void;
}

function Results({ data, slots, period, isUpdating, failed, onPeriodChange }: ResultsProps) {
  const funds = useMemo(
    () =>
      slots.flatMap((code, slot): PlacedFund[] => {
        const fund = data.funds.find(({ schemeCode }) => schemeCode === code);
        return fund ? [{ ...fund, slot, shortName: nameOf(fund, data.funds) }] : [];
      }),
    [data, slots],
  );
  const unknown = data.unknownCodes.filter((code) => slots.includes(code));
  const warnings = data.warnings.filter((warning) => warning !== 'DIFFERENT_INDUSTRY_NAMES');

  return (
    <div className="grid grid-cols-1 gap-4.5" aria-busy={isUpdating}>
      {isUpdating && (
        <p role="status" className="text-note text-muted">
          Updating the comparison
        </p>
      )}
      {failed && (
        <Notice tone="warning" live title="The comparison could not be refreshed">
          It may be out of date.
        </Notice>
      )}
      {unknown.length > 0 && !isUpdating && (
        <Notice
          tone="warning"
          title={
            unknown.length === 1
              ? `No fund with the scheme code ${unknown[0]} is available`
              : `No funds with the scheme codes ${unknown.join(', ')} are available`
          }
        >
          {funds.length > 1 ? 'The others are compared below.' : 'Remove it and add another fund.'}
        </Notice>
      )}
      {funds.length > 1 && (
        <>
          {warnings.length > 0 && !isUpdating && (
            <Notice tone="warning" title="These funds are not like for like">
              <ul className="grid list-disc gap-0.5 pl-4.5">
                {warnings.map((warning) => (
                  <li key={warning}>{warningTexts[warning]}</li>
                ))}
              </ul>
            </Notice>
          )}
          <GrowthCard funds={funds} period={period} onPeriodChange={onPeriodChange} />
          <ComparisonTable funds={funds} returnsEndDate={data.returnsEndDate} />
          <TopHoldingsCard funds={funds} />
          <IndustryCard
            funds={funds}
            namesDiffer={data.warnings.includes('DIFFERENT_INDUSTRY_NAMES')}
          />
          <OverlapCard funds={funds} overlaps={data.overlaps} />
          <Notice title="What is not compared">
            <p>
              Fund size (AUM) and expense ratios, because no approved source has them. Benchmark
              returns, because FundPulse has no licence for index data. Risk figures such as
              volatility, because they are not built yet.
            </p>
          </Notice>
        </>
      )}
      <p className="max-w-[92ch] text-note text-muted">
        {PAST_PERFORMANCE} FundPulse does not rank funds and does not know what suits you.{' '}
        {data.sources.join('. ')}
      </p>
    </div>
  );
}

/** Adds the plan when the comparison has another plan of a fund with the same name. */
function nameOf(fund: ComparedFund, all: readonly ComparedFund[]): string {
  const hasTwin = all.some(
    ({ schemeCode, name }) => name === fund.name && schemeCode !== fund.schemeCode,
  );
  return hasTwin ? `${fund.name} (${describePlan(fund)}, ${fund.schemeCode})` : fund.name;
}
