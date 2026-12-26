import { formatDay, formatPointChange, formatRatio, formatWeight } from '@/lib/format';
import type { MetricValue, NoMetric, RiskMetric, RiskPeriod, RiskWarning } from './risk-data';

export const riskPeriodChoices: readonly { value: RiskPeriod; label: string }[] = [
  { value: '1Y', label: '1 year' },
  { value: '3Y', label: '3 years' },
  { value: '5Y', label: '5 years' },
];

export const metricTexts: Record<RiskMetric, { label: string; unit: string; meaning: string }> = {
  STANDARD_DEVIATION: {
    label: 'Standard deviation',
    unit: 'per year',
    meaning:
      'How widely the weekly returns varied around their average, up as well as down. A higher figure means that the NAV moved more.',
  },
  MAXIMUM_DRAWDOWN: {
    label: 'Maximum drawdown',
    unit: 'in the whole period',
    meaning: 'The largest fall from a peak of the NAV to a later low in this period.',
  },
  SHARPE_RATIO: {
    label: 'Sharpe ratio',
    unit: 'per year',
    meaning:
      'The average return above the risk-free rate for each point of standard deviation. Below zero, a higher figure does not mean a better result.',
  },
  SORTINO_RATIO: {
    label: 'Sortino ratio',
    unit: 'per year',
    meaning: 'Like the Sharpe ratio, but only weeks below the risk-free rate count as risk.',
  },
  ALPHA: {
    label: 'Alpha',
    unit: 'per year',
    meaning:
      'The average return beyond what the beta and the return of the benchmark explain. Much of it can be chance.',
  },
  BETA: {
    label: 'Beta',
    unit: 'against the benchmark',
    meaning:
      'How much the NAV moved on average when the benchmark moved by 1%. At 1 it moved about as much.',
  },
  TRACKING_ERROR: {
    label: 'Tracking error',
    unit: 'per year',
    meaning: 'How widely the weekly returns varied around those of the benchmark.',
  },
};

export function formatMetric(metric: RiskMetric, value: string): string {
  switch (metric) {
    case 'ALPHA':
      return formatPointChange(value);
    case 'SHARPE_RATIO':
    case 'SORTINO_RATIO':
    case 'BETA':
      return formatRatio(value);
    default:
      return formatWeight(value);
  }
}

/** Short reasons, for tables. */
export const noMetricTexts: Record<NoMetric, string> = {
  BENCHMARK_UNKNOWN: 'Benchmark not stated',
  BENCHMARK_DATA_MISSING: 'No benchmark data',
  RISK_FREE_RATE_MISSING: 'No risk-free rate',
  PERIOD_TOO_SHORT: 'Needs 3 years',
  NOT_ENOUGH_HISTORY: 'NAV history too short',
  TOO_MANY_GAPS: 'Too many weeks missing',
  NOT_DEFINED: 'Not defined, nothing varied',
};

const reasonTexts: Record<Exclude<NoMetric, 'NOT_ENOUGH_HISTORY'>, string> = {
  BENCHMARK_UNKNOWN: 'no source has stated a benchmark for this fund.',
  BENCHMARK_DATA_MISSING:
    'the total return index of the benchmark is needed, and FundPulse has no licence for index data.',
  RISK_FREE_RATE_MISSING:
    'a risk-free rate is needed, and no source for one has been approved yet.',
  PERIOD_TOO_SHORT: 'built on an average return, which is mostly chance over less than 3 years.',
  TOO_MANY_GAPS: 'more than 10% of the weekly returns are missing.',
  NOT_DEFINED: 'the calculation would divide by zero, because nothing varied.',
};

/** Sharpe and Sortino are names of people. */
export function nameInSentence(metric: RiskMetric): string {
  const { label } = metricTexts[metric];
  return metric === 'SHARPE_RATIO' || metric === 'SORTINO_RATIO' ? label : label.toLowerCase();
}

/** One sentence for each reason, with the metrics that it hides. */
export function hiddenMetrics(
  metrics: readonly MetricValue[],
  { startDate, firstNavDate }: { startDate: string; firstNavDate: string | null },
): string[] {
  const byReason = new Map<NoMetric, string[]>();
  for (const { metric, unavailable } of metrics) {
    if (unavailable) {
      byReason.set(unavailable, [...(byReason.get(unavailable) ?? []), nameInSentence(metric)]);
    }
  }
  return [...byReason].map(([reason, names]) => {
    const listed = joinNames(names);
    const text =
      reason === 'NOT_ENOUGH_HISTORY'
        ? `this period needs NAVs from ${formatDay(startDate)}${firstNavDate ? `, and they start on ${formatDay(firstNavDate)}` : ''}.`
        : reasonTexts[reason];
    return `${listed.charAt(0).toUpperCase()}${listed.slice(1)}: ${text}`;
  });
}

/** "alpha, beta and tracking error" */
export const joinNames = (names: readonly string[]): string =>
  names.length < 2 ? names.join() : `${names.slice(0, -1).join(', ')} and ${names.at(-1)}`;

export const riskWarningTexts: Record<RiskWarning, string> = {
  DIFFERENT_CATEGORIES:
    'The funds are from different categories. A debt fund moves less than an equity fund by its nature, which does not make it a better one.',
  DIFFERENT_PLANS: 'Direct and Regular plans are mixed. They have different costs.',
  DIFFERENT_BENCHMARKS:
    'Alpha, beta and tracking error are measured against different benchmarks, so they cannot be compared across these funds.',
  LARGE_NAV_CHANGE:
    'At least one fund has a NAV more than 20% away from the one before it. That can be a market fall, missing days or a change in the value of a unit.',
};

export const NOT_A_FORECAST =
  'These figures describe the past. They do not limit what can be lost, and they are not a rating or a recommendation.';
