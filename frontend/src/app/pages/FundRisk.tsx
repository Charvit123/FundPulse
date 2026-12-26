import { useSearchParams } from 'react-router';
import { ButtonLink } from '@/components/Button';
import { Card } from '@/components/Card';
import { Notice } from '@/components/Notice';
import { ErrorState, UnavailableState } from '@/components/PanelState';
import { LoadingState } from '@/components/Skeleton';
import { describePlan, riskPath } from '@/features/funds/describe-fund';
import { describeUnavailable } from '@/features/performance/describe-performance';
import { DrawdownCard } from '@/features/risk/DrawdownCard';
import { RiskAssumptions } from '@/features/risk/RiskAssumptions';
import type { PlanRisk } from '@/features/risk/risk-data';
import { RiskMetricsCard } from '@/features/risk/RiskMetricsCard';
import { useFundRisk } from '@/features/risk/use-risk';
import { useFundContext } from './fund-context';

/** How much the official NAV of one plan moved and fell. The period is in the address. */
export function FundRisk() {
  const { fund, schemeCode } = useFundContext();
  const [params, setParams] = useSearchParams();
  const { data, error, refetch } = useFundRisk(schemeCode);

  if (!data) {
    return (
      <Card>
        {error ? (
          <ErrorState error={error} onRetry={() => void refetch()} />
        ) : (
          <LoadingState label="risk figures" rows={6} />
        )}
      </Card>
    );
  }
  const { plan } = data;
  const risk = choosePeriod(plan, params.get('period'));
  if (!risk) {
    const selected = fund.plans.find((item) => item.schemeCode === schemeCode);
    const growth = fund.plans.filter(
      (item) => item.option === 'GROWTH' && item.schemeCode !== schemeCode,
    );
    const alternative = growth.find((item) => item.plan === selected?.plan) ?? growth[0];
    return (
      <Card>
        <div className="grid justify-items-start gap-3">
          <UnavailableState
            title="Risk figures are not available for this plan"
            description={describeUnavailable(plan.unavailable ?? 'NO_NAV').description}
          />
          {selected?.option !== 'GROWTH' && alternative && (
            <ButtonLink to={riskPath(alternative.schemeCode)} variant="secondary">
              Open {describePlan(alternative)}
            </ButtonLink>
          )}
        </div>
      </Card>
    );
  }
  return (
    <>
      {error && (
        <Notice tone="warning" live title="The risk figures could not be refreshed">
          They may be out of date.
        </Notice>
      )}
      <RiskMetricsCard
        data={data}
        risk={risk}
        onPeriodChange={(period) =>
          setParams({ period }, { preventScrollReset: true, replace: true })
        }
      />
      <DrawdownCard
        key={`${schemeCode} ${risk.period}`}
        schemeCode={schemeCode}
        period={risk.period}
      />
      <RiskAssumptions benchmark={plan.benchmark} riskFreeRate={data.riskFreeRate} />
    </>
  );
}

/** The one in the address. Otherwise three years, or one year when the NAVs do not go back that far. */
function choosePeriod({ periods }: PlanRisk, wanted: string | null) {
  const hasFigures = periods.filter(({ metrics }) => metrics.some(({ value }) => value !== null));
  return (
    periods.find(({ period }) => period === wanted) ??
    hasFigures.find(({ period }) => period === '3Y') ??
    hasFigures[0] ??
    periods[0]
  );
}
