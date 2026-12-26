import { Card, CardHeader } from '@/components/Card';
import { NOT_A_FORECAST } from './describe-risk';

interface RiskAssumptionsProps {
  /** Undefined when the page shows several funds. */
  benchmark?: string | null;
  riskFreeRate: string | null;
}

/** What the figures are based on and what they cannot say. */
export function RiskAssumptions({ benchmark, riskFreeRate }: RiskAssumptionsProps) {
  return (
    <Card>
      <CardHeader title="How these figures are worked out" />
      <div className="grid max-w-[92ch] gap-3.5">
        <p className="font-semibold">{NOT_A_FORECAST}</p>
        <dl className="grid gap-3 [&_dd]:text-muted [&_dt]:font-semibold">
          <div>
            <dt>Returns</dt>
            <dd>
              Weekly, from the last official NAV from Monday to Friday of each week. A year has 52
              of them. The maximum drawdown uses every NAV instead.
            </dd>
          </div>
          <div>
            <dt>Per year</dt>
            <dd>
              Averages are multiplied by 52 and standard deviations by the square root of 52. That
              assumes that one week says nothing about the next, which is only roughly true.
            </dd>
          </div>
          <div>
            <dt>Missing weeks</dt>
            <dd>
              Never filled in. A figure is shown only when at least 90% of the weekly returns of the
              period can be worked out.
            </dd>
          </div>
          <div>
            <dt>Benchmark</dt>
            <dd>
              {benchmark === undefined
                ? 'The one that each fund states, always with dividends reinvested. '
                : benchmark === null
                  ? 'No source has stated one for this fund. '
                  : `The stated one, ${benchmark}, with dividends reinvested. A fund can have had another benchmark in earlier years. `}
            </dd>
          </div>
          <div>
            <dt>Risk-free rate</dt>
            <dd>
              {riskFreeRate
                ? `${riskFreeRate}, the same for every fund.`
                : 'None is in use, because no source has been approved yet. Metrics that need one are not shown, and no rate is assumed.'}
            </dd>
          </div>
          <div>
            <dt>Limits</dt>
            <dd>
              Only Growth options have figures. Even with all 52 weeks, a standard deviation over
              one year is uncertain by about a tenth of its value, so small differences between
              funds mean nothing. Other sites can show other figures, because many use monthly or
              daily returns.
            </dd>
          </div>
        </dl>
      </div>
    </Card>
  );
}
