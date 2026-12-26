/** Types and checks for the risk endpoints in docs/API_DOCUMENTATION.md. */
import { REASONS, type UnavailableReason } from '@/features/performance/performance-data';
import {
  count,
  day,
  list,
  object,
  oneOf,
  optionalDay,
  optionalText,
  parseOrigin,
  percent,
  text,
  type DataOrigin,
} from '@/lib/parse';

export const RISK_PERIODS = ['1Y', '3Y', '5Y'] as const;
export const RISK_METRICS = [
  'STANDARD_DEVIATION',
  'MAXIMUM_DRAWDOWN',
  'SHARPE_RATIO',
  'SORTINO_RATIO',
  'ALPHA',
  'BETA',
  'TRACKING_ERROR',
] as const;
export const NO_METRIC = [
  'BENCHMARK_UNKNOWN',
  'BENCHMARK_DATA_MISSING',
  'RISK_FREE_RATE_MISSING',
  'PERIOD_TOO_SHORT',
  'NOT_ENOUGH_HISTORY',
  'TOO_MANY_GAPS',
  'NOT_DEFINED',
] as const;
const WARNINGS = [
  'DIFFERENT_CATEGORIES',
  'DIFFERENT_PLANS',
  'DIFFERENT_BENCHMARKS',
  'LARGE_NAV_CHANGE',
] as const;

export type RiskPeriod = (typeof RISK_PERIODS)[number];
export type RiskMetric = (typeof RISK_METRICS)[number];
export type NoMetric = (typeof NO_METRIC)[number];
export type RiskWarning = (typeof WARNINGS)[number];

/** Percentages and ratios stay decimal text, as the API sends them. */
export interface MetricValue {
  metric: RiskMetric;
  /** Null when unavailable says why. */
  value: string | null;
  /** Weekly returns, or NAVs for the maximum drawdown. */
  observations: number;
  unavailable: NoMetric | null;
}

export interface Drawdown {
  percent: string;
  /** Null when the NAV never fell. */
  peakDate: string | null;
  lowDate: string | null;
  /** Null when the NAV was not back at the peak by the end of the period. */
  recoveredDate: string | null;
}

export interface PeriodRisk {
  period: RiskPeriod;
  startDate: string;
  endDate: string;
  expectedReturns: number;
  largeChange: boolean;
  metrics: readonly MetricValue[];
  drawdown: Drawdown | null;
}

export interface PlanRisk {
  schemeCode: string;
  firstNavDate: string | null;
  benchmark: string | null;
  /** Why the plan has no figures at all. */
  unavailable: UnavailableReason | null;
  periods: readonly PeriodRisk[];
}

export interface FundRisk extends DataOrigin {
  /** The name of the series in use. */
  riskFreeRate: string | null;
  plan: PlanRisk;
}

export interface ComparedRisk extends DataOrigin {
  riskFreeRate: string | null;
  warnings: readonly RiskWarning[];
  plans: readonly PlanRisk[];
}

export interface FallHistory extends DataOrigin {
  drawdown: Drawdown | null;
  /** Zero or below, oldest first. Empty when the period has no figures. */
  falls: readonly { at: string; value: string }[];
}

export function parseFundRisk(body: unknown): FundRisk {
  const { data, meta } = object(body);
  const { assumptions, plan } = object(data);
  return { ...parseAssumptions(assumptions), plan: parsePlanRisk(plan), ...parseOrigin(meta) };
}

export function parseComparedRisk(body: unknown): ComparedRisk {
  const { data, meta } = object(body);
  const { assumptions, warnings, plans } = object(data);
  return {
    ...parseAssumptions(assumptions),
    warnings: list(warnings).flatMap((warning) => oneOf(WARNINGS, warning) ?? []),
    plans: list(plans).map(parsePlanRisk),
    ...parseOrigin(meta),
  };
}

export function parseFalls(body: unknown): FallHistory {
  const { data, meta } = object(body);
  const { maximumDrawdown, falls } = object(data);
  return {
    drawdown: parseDrawdown(maximumDrawdown),
    falls: list(falls).map((item) => {
      const fall = object(item);
      return { at: day(fall.navDate), value: percent(fall.percent) };
    }),
    ...parseOrigin(meta),
  };
}

/** The page describes weekly returns, so an answer with another method must not be shown with those words. */
function parseAssumptions(item: unknown): { riskFreeRate: string | null } {
  const { returnFrequency, periodsPerYear, riskFreeRateName } = object(item);
  if (returnFrequency !== 'WEEKLY' || periodsPerYear !== 52) {
    throw new Error('Expected weekly returns');
  }
  return { riskFreeRate: optionalText(riskFreeRateName) };
}

function parsePlanRisk(item: unknown): PlanRisk {
  const { schemeCode, firstNavDate, benchmark, unavailableReason, periods } = object(item);
  return {
    schemeCode: text(schemeCode),
    firstNavDate: optionalDay(firstNavDate),
    benchmark: optionalText(benchmark),
    unavailable: oneOf(REASONS, unavailableReason),
    periods: list(periods).map(parsePeriod),
  };
}

function parsePeriod(item: unknown): PeriodRisk {
  const values = object(item);
  const period = oneOf(RISK_PERIODS, values.period);
  if (!period) throw new Error('period is missing');
  return {
    period,
    startDate: day(values.startDate),
    endDate: day(values.endDate),
    expectedReturns: count(values.expectedReturns),
    largeChange: values.includesLargeNavChange === true,
    metrics: list(values.metrics).map(parseMetric),
    drawdown: parseDrawdown(values.maximumDrawdown),
  };
}

function parseMetric(item: unknown): MetricValue {
  const { metric, value, observations, unavailableReason } = object(item);
  const name = oneOf(RISK_METRICS, metric);
  if (!name) throw new Error('metric is missing');
  const unavailable = oneOf(NO_METRIC, unavailableReason);
  return {
    metric: name,
    value: unavailable ? null : percent(value),
    observations: count(observations),
    unavailable,
  };
}

function parseDrawdown(item: unknown): Drawdown | null {
  if (item === null) return null;
  const values = object(item);
  return {
    percent: percent(values.percent),
    peakDate: optionalDay(values.peakDate),
    lowDate: optionalDay(values.lowDate),
    recoveredDate: optionalDay(values.recoveredDate),
  };
}
