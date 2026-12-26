/** Types and checks for the performance endpoints in docs/API_DOCUMENTATION.md. */
import {
  list,
  object,
  oneOf,
  optionalText,
  parseOrigin,
  parseTotal,
  text,
  type DataOrigin,
} from '@/lib/parse';

const PERIODS = ['1D', '1W', '1M', '3M', '6M', '1Y', '3Y', '5Y', '10Y', 'SINCE_FIRST_NAV'] as const;
const REASONS = [
  'NO_NAV',
  'NOT_PERMITTED',
  'PAYOUT_DATA_MISSING',
  'OPTION_NOT_SUPPORTED',
  'NOT_ENOUGH_HISTORY',
  'NO_NAV_NEAR_START',
  'NO_NAV_NEAR_END',
] as const;
const WARNINGS = ['DIFFERENT_CATEGORIES', 'DIFFERENT_PLANS', 'DIFFERENT_DATES'] as const;
export const ROLLING_WINDOWS = ['1Y', '3Y', '5Y'] as const;

export type ReturnPeriod = (typeof PERIODS)[number];
export type UnavailableReason = (typeof REASONS)[number];
export type ComparisonWarning = (typeof WARNINGS)[number];
export type RollingWindow = (typeof ROLLING_WINDOWS)[number];

export interface DatedNav {
  navDate: string;
  /** Rupees per unit, exactly as published. */
  value: string;
}

/** Percentages stay decimal text, as the API sends them. */
export interface PeriodReturn {
  period: ReturnPeriod;
  start: DatedNav | null;
  end: DatedNav | null;
  returnPercent: string | null;
  /** Null for periods up to one year. */
  annualisedPercent: string | null;
  largeChange: boolean;
  unavailable: UnavailableReason | null;
}

interface PlanReturns {
  firstNavDate: string | null;
  unavailable: UnavailableReason | null;
  /** Empty when the plan has no returns at all. */
  periods: readonly PeriodReturn[];
}

export interface Performance extends PlanReturns, DataOrigin {
  endDate: string | null;
}

export interface ComparedPlan extends PlanReturns {
  schemeCode: string;
}

export interface ComparedPerformance extends DataOrigin {
  endDate: string | null;
  warnings: readonly ComparisonWarning[];
  plans: readonly ComparedPlan[];
}

export interface RollingPoint {
  startDate: string;
  endDate: string;
  returnPercent: string;
}

export interface RollingReturns extends DataOrigin {
  annualised: boolean;
  unavailable: UnavailableReason | null;
  skipped: number;
  /** Null when there are no returns. */
  summary: { minimum: string; median: string; maximum: string } | null;
  largeChanges: readonly string[];
  /** Oldest first. */
  returns: readonly RollingPoint[];
}

export interface DailyNav extends DatedNav {
  previousNavDate: string | null;
  returnPercent: string | null;
  largeChange: boolean;
  unavailable: UnavailableReason | null;
}

export interface DailyNavs extends DataOrigin {
  /** Newest first. */
  days: readonly DailyNav[];
  total: number;
}

export interface NavSeries extends DataOrigin {
  /** Oldest first. Days without a published NAV are missing. */
  navs: readonly DatedNav[];
}

export function parsePerformance(body: unknown): Performance {
  const { data, meta } = object(body);
  return { ...parsePlan(data), endDate: optionalDay(object(data).endDate), ...parseOrigin(meta) };
}

export function parseComparedPerformance(body: unknown): ComparedPerformance {
  const { data, meta } = object(body);
  const { endDate, warnings, plans } = object(data);
  return {
    endDate: optionalDay(endDate),
    warnings: list(warnings).flatMap((warning) => oneOf(WARNINGS, warning) ?? []),
    plans: list(plans).map((plan) => ({
      schemeCode: text(object(plan).schemeCode),
      ...parsePlan(plan),
    })),
    ...parseOrigin(meta),
  };
}

export function parseRollingReturns(body: unknown): RollingReturns {
  const { data, meta } = object(body);
  const { annualised, unavailableReason, skipped, returns, largeNavChanges, ...summary } =
    object(data);
  const points = list(returns).map((point) => {
    const { startDate, endDate, returnPercent } = object(point);
    return {
      startDate: day(startDate),
      endDate: day(endDate),
      returnPercent: percent(returnPercent),
    };
  });
  return {
    annualised: annualised === true,
    unavailable: oneOf(REASONS, unavailableReason),
    skipped: typeof skipped === 'number' ? skipped : 0,
    summary:
      points.length === 0
        ? null
        : {
            minimum: percent(summary.minimumPercent),
            median: percent(summary.medianPercent),
            maximum: percent(summary.maximumPercent),
          },
    largeChanges: list(largeNavChanges).map(day),
    returns: points,
    ...parseOrigin(meta),
  };
}

export function parseDailyNavs(body: unknown): DailyNavs {
  const { data, page, meta } = object(body);
  return {
    days: list(data).map((item) => {
      const { previousNavDate, returnPercent, largeNavChange, unavailableReason } = object(item);
      return {
        ...parseNav(item),
        previousNavDate: optionalDay(previousNavDate),
        returnPercent: returnPercent === null ? null : percent(returnPercent),
        largeChange: largeNavChange === true,
        unavailable: oneOf(REASONS, unavailableReason),
      };
    }),
    total: parseTotal(page),
    ...parseOrigin(meta),
  };
}

export function parseNavSeries(body: unknown): NavSeries {
  const { data, meta } = object(body);
  return { navs: list(data).map(parseNav), ...parseOrigin(meta) };
}

function parsePlan(item: unknown): PlanReturns {
  const { firstNavDate, unavailableReason, periods } = object(item);
  return {
    firstNavDate: optionalDay(firstNavDate),
    unavailable: oneOf(REASONS, unavailableReason),
    periods: list(periods).map(parsePeriod),
  };
}

function parsePeriod(item: unknown): PeriodReturn {
  const values = object(item);
  const period = oneOf(PERIODS, values.period);
  if (!period) throw new Error('period is missing');
  const unavailable = oneOf(REASONS, values.unavailableReason);
  return {
    period,
    unavailable,
    start: unavailable ? null : parseNav(values.startNav),
    end: unavailable ? null : parseNav(values.endNav),
    returnPercent: unavailable ? null : percent(values.returnPercent),
    annualisedPercent:
      values.annualisedReturnPercent === null ? null : percent(values.annualisedReturnPercent),
    largeChange: values.includesLargeNavChange === true,
  };
}

function parseNav(item: unknown): DatedNav {
  const { navDate, value } = object(item);
  if (!/^\d+(\.\d+)?$/.test(text(value))) throw new Error('Expected a decimal number');
  return { navDate: day(navDate), value: text(value) };
}

function percent(value: unknown): string {
  if (!/^-?\d+\.\d+$/.test(text(value))) throw new Error('Expected a percentage');
  return text(value);
}

function day(value: unknown): string {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(text(value))) throw new Error('Expected a day');
  return text(value);
}

function optionalDay(value: unknown): string | null {
  return optionalText(value) === null ? null : day(value);
}
