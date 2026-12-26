import { ArrowLeftRight } from 'lucide-react';
import { useMemo } from 'react';
import { useNavigate, useSearchParams } from 'react-router';
import { Notice } from '@/components/Notice';
import { PAST_PERFORMANCE } from '@/features/performance/describe-performance';
import type { Comparison } from './comparison-data';
import {
  codesOf,
  comparePath,
  readComparison,
  type GrowthPeriod,
  type Slots,
} from './comparison-search';
import { ComparisonTable } from './ComparisonTable';
import { placeFunds, warningTexts } from './describe-comparison';
import { FundSetPage } from './FundSetPage';
import { GrowthCard } from './GrowthCard';
import { OverlapCard } from './OverlapCard';
import { IndustryCard, TopHoldingsCard } from './PortfolioCards';
import { useComparison } from './use-comparison';

/** Two to five plans side by side. The funds and the period are in the address, so a comparison can be shared. */
export function ComparisonPage({ title, purpose }: { title: string; purpose: string }) {
  const [params] = useSearchParams();
  const navigate = useNavigate();
  const { slots, tooMany, period } = readComparison(params);
  const comparison = useComparison(codesOf(slots));
  // At once, so that a second quick click adds to this list and not to the one before it.
  const go = (next: Slots, nextPeriod: GrowthPeriod = period) =>
    void navigate(comparePath(next, nextPeriod), { preventScrollReset: true, flushSync: true });

  return (
    <FundSetPage
      title={title}
      purpose={purpose}
      icon={ArrowLeftRight}
      slots={slots}
      tooMany={tooMany}
      onSlotsChange={(next) => go(next)}
      answer={comparison}
      footer={`${PAST_PERFORMANCE} FundPulse does not rank funds and does not know what suits you.`}
    >
      {(data, isUpdating) => (
        <Results
          data={data}
          slots={slots}
          period={period}
          isUpdating={isUpdating}
          onPeriodChange={(next) => go(slots, next)}
        />
      )}
    </FundSetPage>
  );
}

interface ResultsProps {
  data: Comparison;
  slots: Slots;
  period: GrowthPeriod;
  /** Still shows the earlier funds while others load. */
  isUpdating: boolean;
  onPeriodChange: (period: GrowthPeriod) => void;
}

function Results({ data, slots, period, isUpdating, onPeriodChange }: ResultsProps) {
  const funds = useMemo(() => placeFunds(slots, data.funds), [data, slots]);
  const warnings = data.warnings.filter((warning) => warning !== 'DIFFERENT_INDUSTRY_NAMES');

  return (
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
      <OverlapCard funds={funds} overlaps={data.overlaps} slots={slots} />
      <Notice title="What is not compared">
        <p>
          Fund size (AUM) and expense ratios, because no approved source has them. Benchmark
          returns, alpha, beta and tracking error, because FundPulse has no licence for index data.
          Sharpe and Sortino ratios, because no source for a risk-free rate is approved.
        </p>
      </Notice>
    </>
  );
}
