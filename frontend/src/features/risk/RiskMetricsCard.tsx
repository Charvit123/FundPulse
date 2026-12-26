import { Badge } from '@/components/Badge';
import { Card, CardHeader } from '@/components/Card';
import { ChoiceBar } from '@/components/ChoiceBar';
import { LARGE_CHANGE } from '@/features/performance/describe-performance';
import { formatDay } from '@/lib/format';
import { formatMetric, hiddenMetrics, metricTexts, riskPeriodChoices } from './describe-risk';
import type { FundRisk, MetricValue, PeriodRisk, RiskPeriod } from './risk-data';

interface RiskMetricsCardProps {
  data: FundRisk;
  risk: PeriodRisk;
  onPeriodChange: (period: RiskPeriod) => void;
}

/** Only metrics with a value get a tile. The others are listed with the reason. */
export function RiskMetricsCard({ data, risk, onPeriodChange }: RiskMetricsCardProps) {
  const shown = risk.metrics.flatMap(({ value, ...metric }) =>
    value === null ? [] : [{ ...metric, value }],
  );
  const hidden = hiddenMetrics(risk.metrics, {
    startDate: risk.startDate,
    firstNavDate: data.plan.firstNavDate,
  });
  return (
    <Card>
      <CardHeader
        title="How much the NAV moved"
        description={`From official NAVs between ${formatDay(risk.startDate)} and ${formatDay(risk.endDate)}, the last whole week.`}
        aside={data.demo && <Badge tone="gold">Demo data, not real figures</Badge>}
      />
      <div className="grid gap-4.5">
        <div className="flex">
          <ChoiceBar
            label="Period of the risk figures"
            choices={riskPeriodChoices}
            value={risk.period}
            onChange={onPeriodChange}
          />
        </div>
        {shown.length > 0 && (
          <ul
            className="grid gap-3.5 tablet:grid-cols-[repeat(auto-fit,minmax(18rem,1fr))]"
            aria-label="Risk figures"
          >
            {shown.map((metric) => (
              <MetricTile key={metric.metric} metric={metric} risk={risk} />
            ))}
          </ul>
        )}
        {risk.largeChange && shown.length > 0 && (
          <p className="max-w-[92ch] font-semibold">{LARGE_CHANGE}</p>
        )}
        {hidden.length > 0 && (
          <section>
            <h3 className="font-semibold">Not shown for this period</h3>
            <ul className="grid max-w-[92ch] list-disc gap-1 pl-5 text-muted">
              {hidden.map((text) => (
                <li key={text}>{text}</li>
              ))}
            </ul>
          </section>
        )}
        <p className="text-note text-muted">{data.sources.join('. ')}</p>
      </div>
    </Card>
  );
}

function MetricTile({
  metric: { metric, value, observations },
  risk,
}: {
  metric: MetricValue & { value: string };
  risk: PeriodRisk;
}) {
  const { label, unit, meaning } = metricTexts[metric];
  return (
    <li className="flex flex-col rounded-tile border border-line bg-chip/40 p-4.5">
      <h3 className="font-semibold">{label}</h3>
      <p className="mt-1">
        <span className="font-serif text-metric font-semibold">{formatMetric(metric, value)}</span>{' '}
        <span className="text-note text-muted">{unit}</span>
      </p>
      <p className="mt-1.5 mb-3">{meaning}</p>
      <p className="mt-auto text-note text-muted">
        {metric === 'MAXIMUM_DRAWDOWN'
          ? `From every NAV, ${observations} in total`
          : `From ${observations} of ${risk.expectedReturns} weekly returns`}
      </p>
    </li>
  );
}
