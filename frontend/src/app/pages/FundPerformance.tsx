import { useSearchParams } from 'react-router';
import { ButtonLink } from '@/components/Button';
import { describePlan, performancePath } from '@/features/funds/describe-fund';
import { chartPeriods, DEFAULT_CHART_PERIOD } from '@/features/performance/chart-period';
import { NavChartCard } from '@/features/performance/NavChartCard';
import { PerformanceNotes } from '@/features/performance/PerformanceNotes';
import { ReturnsCard } from '@/features/performance/ReturnsCard';
import { RollingReturnsCard } from '@/features/performance/RollingReturnsCard';
import { useFundContext } from './fund-context';

/** Past returns of one plan. Estimates never appear here. */
export function FundPerformance() {
  const { fund, schemeCode } = useFundContext();
  const [params, setParams] = useSearchParams();
  const period =
    chartPeriods.find(({ value }) => value === params.get('period'))?.value ?? DEFAULT_CHART_PERIOD;

  const selected = fund.plans.find((plan) => plan.schemeCode === schemeCode);
  const isGrowth = selected?.option === 'GROWTH';
  const growth = fund.plans.filter((plan) => plan.option === 'GROWTH');
  const alternative = growth.find((plan) => plan.plan === selected?.plan) ?? growth[0];

  return (
    <>
      <NavChartCard
        schemeCode={schemeCode}
        period={period}
        onPeriodChange={(next) =>
          setParams(next === DEFAULT_CHART_PERIOD ? {} : { period: next }, {
            preventScrollReset: true,
          })
        }
      />
      <ReturnsCard
        schemeCode={schemeCode}
        alternative={
          !isGrowth &&
          alternative && (
            <ButtonLink to={performancePath(alternative.schemeCode)} variant="secondary">
              Open {describePlan(alternative)}
            </ButtonLink>
          )
        }
      />
      {isGrowth && <RollingReturnsCard schemeCode={schemeCode} />}
      <PerformanceNotes benchmarkName={fund.benchmarkName} />
    </>
  );
}
