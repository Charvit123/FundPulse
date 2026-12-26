/** Types and checks for the accuracy endpoints in docs/API_DOCUMENTATION.md. */
import { WITHHELD, type WithheldReason } from '@/features/indicative-nav/estimate-data';
import {
  count,
  day,
  list,
  object,
  oneOf,
  optionalPercent,
  optionalText,
  parseOrigin,
  parseTotal,
  percent,
  text,
  type DataOrigin,
} from '@/lib/parse';

export const ACCURACY_PERIODS = ['1M', '3M', '6M', '1Y'] as const;
export const BASES = ['LAST_INTRADAY', 'OFFICIAL_CLOSE'] as const;
const UNAVAILABLE = [
  'CATEGORY_NOT_SUPPORTED',
  'PAYOUT_DATA_MISSING',
  'OPTION_NOT_SUPPORTED',
  'NO_RESULTS',
  'NOT_PERMITTED',
  'NOT_RELEASED',
] as const;
const EXCLUSIONS = [
  'NO_ESTIMATE',
  'ESTIMATE_NOT_NEAR_CLOSE',
  'ESTIMATE_WITHHELD',
  'SOURCE_NOT_PERMITTED',
  'NO_BASE_NAV',
  'NO_OFFICIAL_NAV',
  'LARGE_NAV_CHANGE',
] as const;
const GROUPS = [
  'COVERAGE_COMPLETE',
  'COVERAGE_PARTIAL',
  'PORTFOLIO_UP_TO_15_DAYS',
  'PORTFOLIO_16_TO_30_DAYS',
  'PORTFOLIO_OVER_30_DAYS',
] as const;

export type AccuracyPeriod = (typeof ACCURACY_PERIODS)[number];
export type EstimateBasis = (typeof BASES)[number];
export type NoAccuracyReason = (typeof UNAVAILABLE)[number];
export type ExclusionReason = (typeof EXCLUSIONS)[number];
export type AccuracyGroupName = (typeof GROUPS)[number];

export interface AccuracyScope {
  estimateVersion: string;
  accuracyVersion: string;
  /** To choose from. Results of two versions are never combined. */
  estimateVersions: readonly string[];
  from: string;
  to: string;
}

/** Sizes of errors in percent of the official NAV, as decimal text. */
export interface ErrorSize {
  median: string;
  mean: string;
  percentile95: string;
  largest: string;
}

export interface AccuracyStatistics {
  error: ErrorSize;
  /** The same for a forecast that the NAV does not change. */
  noChange: ErrorSize;
  /** Above zero when the estimates were too high on average. */
  averageSigned: string;
  closerThanNoChange: string;
  averageCoverage: string;
  averagePortfolioAge: string;
}

export interface AccuracySummary {
  /** Funds times days. */
  comparisons: number;
  days: number;
  funds: number;
  excluded: number;
  requiredDays: number;
  /** Null with fewer days than required. */
  statistics: AccuracyStatistics | null;
}

export interface AccuracyGroup {
  group: AccuracyGroupName;
  summary: AccuracySummary;
}

export interface ExclusionCount {
  reason: ExclusionReason;
  count: number;
}

/** What the answers for all funds and for one plan have in common. */
export interface AccuracyFigures extends DataOrigin {
  scope: AccuracyScope;
  unavailable: NoAccuracyReason | null;
  summary: AccuracySummary;
  groups: readonly AccuracyGroup[];
  exclusions: readonly ExclusionCount[];
}

export interface DayError {
  date: string;
  /** Without a sign. */
  error: string;
  noChangeError: string;
}

export interface AccuracyOverview extends AccuracyFigures {
  /** Medians over the funds. Days on which every fund was left out are missing. */
  days: readonly DayError[];
  categories: readonly { code: string; name: string }[];
}

export interface NavComparison {
  indicativeNav: string;
  officialNav: string;
  estimatedChange: string;
  officialChange: string;
  /** In rupees. Above zero when the estimate was too high. */
  signedError: string;
  errorPercent: string;
  noChangeErrorPercent: string;
  coverage: string;
  portfolioDate: string;
  portfolioAgeDays: number;
}

export interface DayResult {
  date: string;
  /** Null when there is a comparison. */
  exclusion: ExclusionReason | null;
  withheld: WithheldReason | null;
  /** The newest price time in the estimate. */
  valuationAt: Date | null;
  comparison: NavComparison | null;
}

export interface PlanAccuracy extends AccuracyFigures {
  /** Newest first. */
  results: readonly DayResult[];
}

export interface FundAccuracy {
  schemeCode: string;
  fundName: string;
  amcName: string;
  summary: AccuracySummary;
}

export interface FundAccuracyList extends DataOrigin {
  funds: readonly FundAccuracy[];
  total: number;
}

export function parseOverview(body: unknown): AccuracyOverview {
  const { data, meta } = object(body);
  const values = object(data);
  return {
    ...parseFigures(values),
    days: list(values.days).flatMap((item) => {
      const { date, medianAbsoluteErrorPercent, medianNoChangeErrorPercent } = object(item);
      const error = optionalPercent(medianAbsoluteErrorPercent);
      return error === null
        ? []
        : [{ date: day(date), error, noChangeError: percent(medianNoChangeErrorPercent) }];
    }),
    categories: list(values.categories).map((item) => {
      const { code, name } = object(item);
      return { code: text(code), name: text(name) };
    }),
    ...parseOrigin(meta),
  };
}

export function parsePlanAccuracy(body: unknown): PlanAccuracy {
  const { data, meta } = object(body);
  const values = object(data);
  return {
    ...parseFigures(values),
    results: list(values.results).map(parseResult),
    ...parseOrigin(meta),
  };
}

export function parseFundAccuracies(body: unknown): FundAccuracyList {
  const { data, page, meta } = object(body);
  return {
    funds: list(data).map((item) => {
      const { schemeCode, fundName, amcName, summary } = object(item);
      return {
        schemeCode: text(schemeCode),
        fundName: text(fundName),
        amcName: text(amcName),
        summary: parseSummary(summary),
      };
    }),
    total: parseTotal(page),
    ...parseOrigin(meta),
  };
}

function parseFigures(values: Record<string, unknown>) {
  const scope = object(values.scope);
  return {
    scope: {
      estimateVersion: text(scope.estimateVersion),
      accuracyVersion: text(scope.accuracyVersion),
      estimateVersions: list(scope.estimateVersions).map(text),
      from: day(scope.from),
      to: day(scope.to),
    },
    unavailable: oneOf(UNAVAILABLE, values.unavailableReason),
    summary: parseSummary(values.summary),
    groups: list(values.groups).map((item) => {
      const { group, summary } = object(item);
      return { group: required(oneOf(GROUPS, group)), summary: parseSummary(summary) };
    }),
    exclusions: list(values.exclusions).map((item) => {
      const exclusion = object(item);
      return {
        reason: required(oneOf(EXCLUSIONS, exclusion.reason)),
        count: count(exclusion.count),
      };
    }),
  };
}

function required<T>(value: T | null): T {
  if (value === null) throw new Error('A name is missing');
  return value;
}

function parseSummary(item: unknown): AccuracySummary {
  const { comparisons, days, funds, excluded, requiredDays, statistics } = object(item);
  const summary = {
    comparisons: count(comparisons),
    days: count(days),
    funds: count(funds),
    excluded: count(excluded),
    requiredDays: count(requiredDays),
    statistics: statistics === null ? null : parseStatistics(statistics),
  };
  // The page must never state an accuracy that rests on too few days.
  if (summary.statistics && summary.days < summary.requiredDays) {
    throw new Error('Statistics from too few days');
  }
  return summary;
}

function parseStatistics(item: unknown): AccuracyStatistics {
  const values = object(item);
  return {
    error: parseSize(values.absoluteError),
    noChange: parseSize(values.noChangeError),
    averageSigned: percent(values.averageSignedErrorPercent),
    closerThanNoChange: percent(values.closerThanNoChangePercent),
    averageCoverage: percent(values.averageCoveragePercent),
    averagePortfolioAge: percent(values.averagePortfolioAgeDays),
  };
}

function parseSize(item: unknown): ErrorSize {
  const { medianPercent, meanPercent, percentile95Percent, largestPercent } = object(item);
  return {
    median: percent(medianPercent),
    mean: percent(meanPercent),
    percentile95: percent(percentile95Percent),
    largest: percent(largestPercent),
  };
}

function parseResult(item: unknown): DayResult {
  const { date, exclusionReason, withheldReason, valuationAt, comparison } = object(item);
  const exclusion = oneOf(EXCLUSIONS, exclusionReason);
  if ((exclusion === null) === (comparison === null)) {
    throw new Error('Expected a comparison or a reason');
  }
  const at = optionalText(valuationAt);
  return {
    date: day(date),
    exclusion,
    withheld: oneOf(WITHHELD, withheldReason),
    valuationAt: at === null ? null : new Date(at),
    comparison: comparison === null ? null : parseComparison(comparison),
  };
}

function parseComparison(item: unknown): NavComparison {
  const values = object(item);
  return {
    indicativeNav: percent(values.indicativeNav),
    officialNav: percent(values.officialNav),
    estimatedChange: percent(values.estimatedChangePercent),
    officialChange: percent(values.officialChangePercent),
    signedError: percent(values.signedError),
    errorPercent: percent(values.errorPercent),
    noChangeErrorPercent: percent(values.noChangeErrorPercent),
    coverage: percent(values.coveragePercent),
    portfolioDate: day(values.portfolioDate),
    portfolioAgeDays: count(values.portfolioAgeDays),
  };
}
