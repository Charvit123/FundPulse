/** Types and checks for the comparison endpoints in docs/API_DOCUMENTATION.md. */
import { parsePlan, type FundPlan } from '@/features/funds/fund-data';
import {
  parseNav,
  PERIODS,
  REASONS,
  type DatedNav,
  type ReturnPeriod,
  type UnavailableReason,
} from '@/features/performance/performance-data';
import {
  count,
  day,
  list,
  object,
  oneOf,
  optionalDay,
  optionalPercent,
  optionalText,
  parseOrigin,
  percent,
  text,
  type DataOrigin,
} from '@/lib/parse';

const RISK_PERIODS = ['1Y', '3Y', '5Y'] as const;
const NO_RISK = ['NOT_ENOUGH_HISTORY', 'TOO_MANY_GAPS'] as const;
const WARNINGS = [
  'DIFFERENT_CATEGORIES',
  'DIFFERENT_BENCHMARKS',
  'DIFFERENT_PLANS',
  'DIFFERENT_OPTIONS',
  'UNKNOWN_DETAILS',
  'DIFFERENT_NAV_DATES',
  'DIFFERENT_RETURN_DATES',
  'DIFFERENT_HISTORY',
  'DIFFERENT_PORTFOLIO_DATES',
  'DIFFERENT_INDUSTRY_NAMES',
  'SAME_FUND',
] as const;
export const NO_PORTFOLIO = ['AMC_NOT_COVERED', 'NOT_PERMITTED', 'NOT_RECEIVED'] as const;
export const NO_OVERLAP = ['NO_PORTFOLIO', 'NO_SHARES'] as const;

export type ComparisonWarning = (typeof WARNINGS)[number];
export type PortfolioUnavailable = (typeof NO_PORTFOLIO)[number];
export type OverlapUnavailable = (typeof NO_OVERLAP)[number];

/** Percentages stay decimal text, as the API sends them. */
export interface ComparedReturn {
  period: ReturnPeriod;
  startDate: string | null;
  returnPercent: string | null;
  /** Null for periods up to one year. */
  annualisedPercent: string | null;
  largeChange: boolean;
  unavailable: UnavailableReason | null;
}

/** The two risk figures that need nothing but official NAVs. */
export interface ComparedRiskPeriod {
  period: (typeof RISK_PERIODS)[number];
  startDate: string;
  endDate: string;
  /** Per year. */
  standardDeviation: string | null;
  /** Zero or below. */
  maximumDrawdown: string | null;
  largeChange: boolean;
  unavailable: (typeof NO_RISK)[number] | null;
}

export interface Weight {
  /** Null when the fund house gives no name. */
  name: string | null;
  weightPercent: string;
}

export interface ComparedPortfolio {
  asOfDate: string;
  ageDays: number;
  overdue: boolean;
  holdings: number;
  holdingsWithoutWeight: number;
  largestPercent: string | null;
  topTenPercent: string | null;
  equityWithoutIsinPercent: string;
  topHoldings: readonly Weight[];
  industries: readonly Weight[];
}

export interface ComparedFund extends FundPlan {
  name: string;
  amcName: string;
  categoryName: string | null;
  benchmarkName: string | null;
  /** Closed or merged into another fund. */
  ended: boolean;
  officialNav: DatedNav | null;
  returns: {
    firstNavDate: string | null;
    unavailable: UnavailableReason | null;
    periods: readonly ComparedReturn[];
  };
  risk: { unavailable: UnavailableReason | null; periods: readonly ComparedRiskPeriod[] };
  /** The reason when there is no portfolio. */
  portfolio: ComparedPortfolio | PortfolioUnavailable;
}

export interface CommonStock {
  name: string | null;
  isin: string;
  firstPercent: string;
  secondPercent: string;
}

export interface PairOverlap {
  first: string;
  second: string;
  /** The reason when there is no percentage. */
  percent: string | null;
  unavailable: OverlapUnavailable | null;
  sameFund: boolean;
  commonStocks: number;
  commonStocksWithoutWeight: number;
  largest: readonly CommonStock[];
}

export interface Comparison extends DataOrigin {
  returnsEndDate: string | null;
  warnings: readonly ComparisonWarning[];
  unknownCodes: readonly string[];
  funds: readonly ComparedFund[];
  overlaps: readonly PairOverlap[];
}

export interface GrowthLine {
  schemeCode: string;
  unavailable: UnavailableReason | null;
  largeChange: boolean;
  /** Oldest first. The first is 100. */
  points: readonly { at: string; value: string }[];
}

export interface Growth extends DataOrigin {
  startDate: string | null;
  endDate: string | null;
  lines: readonly GrowthLine[];
}

export function parseComparison(body: unknown): Comparison {
  const { data, meta } = object(body);
  const { returnsEndDate, warnings, unknownSchemeCodes, funds, overlaps } = object(data);
  return {
    returnsEndDate: optionalDay(returnsEndDate),
    warnings: list(warnings).flatMap((warning) => oneOf(WARNINGS, warning) ?? []),
    unknownCodes: list(unknownSchemeCodes).map(text),
    funds: list(funds).map(parseFund),
    overlaps: list(overlaps).map(parseOverlap),
    ...parseOrigin(meta),
  };
}

export function parseGrowth(body: unknown): Growth {
  const { data, meta } = object(body);
  const { startDate, endDate, plans } = object(data);
  return {
    startDate: optionalDay(startDate),
    endDate: optionalDay(endDate),
    lines: list(plans).map((plan) => {
      const { schemeCode, unavailableReason, includesLargeNavChange, points } = object(plan);
      return {
        schemeCode: text(schemeCode),
        unavailable: oneOf(REASONS, unavailableReason),
        largeChange: includesLargeNavChange === true,
        points: list(points).map((point) => {
          const { navDate, value } = parseNav(point);
          return { at: navDate, value };
        }),
      };
    }),
    ...parseOrigin(meta),
  };
}

function parseFund(item: unknown): ComparedFund {
  const { name, amc, category, benchmark, ended, officialNav, returns, risk, portfolio } =
    object(item);
  const { firstNavDate, unavailableReason, periods } = object(returns);
  return {
    ...parsePlan(item),
    name: text(name),
    amcName: text(object(amc).name),
    categoryName: category === null ? null : text(object(category).name),
    benchmarkName: optionalText(benchmark),
    ended: ended === true,
    officialNav: officialNav === null ? null : parseNav(officialNav),
    returns: {
      firstNavDate: optionalDay(firstNavDate),
      unavailable: oneOf(REASONS, unavailableReason),
      periods: list(periods).map(parseReturn),
    },
    risk: parseRisk(risk),
    portfolio: parsePortfolio(portfolio),
  };
}

function parseRisk(item: unknown): ComparedFund['risk'] {
  const { unavailableReason, periods } = object(item);
  return {
    unavailable: oneOf(REASONS, unavailableReason),
    periods: list(periods).map((entry) => {
      const values = object(entry);
      const period = oneOf(RISK_PERIODS, values.period);
      if (!period) throw new Error('period is missing');
      return {
        period,
        startDate: day(values.startDate),
        endDate: day(values.endDate),
        standardDeviation: optionalPercent(values.standardDeviationPercent),
        maximumDrawdown: optionalPercent(values.maximumDrawdownPercent),
        largeChange: values.includesLargeNavChange === true,
        unavailable: oneOf(NO_RISK, values.unavailableReason),
      };
    }),
  };
}

function parseReturn(item: unknown): ComparedReturn {
  const values = object(item);
  const period = oneOf(PERIODS, values.period);
  if (!period) throw new Error('period is missing');
  const unavailable = oneOf(REASONS, values.unavailableReason);
  return {
    period,
    unavailable,
    startDate: unavailable ? null : day(values.startDate),
    returnPercent: unavailable ? null : percent(values.returnPercent),
    annualisedPercent: optionalPercent(values.annualisedReturnPercent),
    largeChange: values.includesLargeNavChange === true,
  };
}

function parsePortfolio(item: unknown): ComparedPortfolio | PortfolioUnavailable {
  const values = object(item);
  const unavailable = oneOf(NO_PORTFOLIO, values.unavailableReason);
  if (unavailable) return unavailable;
  return {
    asOfDate: day(values.asOfDate),
    ageDays: count(values.ageDays),
    overdue: values.overdue === true,
    holdings: count(values.holdings),
    holdingsWithoutWeight: count(values.holdingsWithoutWeight),
    largestPercent: optionalPercent(values.largestPercent),
    topTenPercent: optionalPercent(values.topTenPercent),
    equityWithoutIsinPercent: percent(values.equityWithoutIsinPercent),
    topHoldings: list(values.topHoldings).map(parseWeight),
    industries: list(values.industries).map(parseWeight),
  };
}

export function parseWeight(item: unknown): Weight {
  const { name, weightPercent } = object(item);
  return { name: optionalText(name), weightPercent: percent(weightPercent) };
}

function parseOverlap(item: unknown): PairOverlap {
  const values = object(item);
  const unavailable = oneOf(NO_OVERLAP, values.unavailableReason);
  return {
    first: text(values.firstSchemeCode),
    second: text(values.secondSchemeCode),
    unavailable,
    percent: unavailable ? null : percent(values.overlapPercent),
    sameFund: values.sameFund === true,
    commonStocks: count(values.commonStocks),
    commonStocksWithoutWeight: count(values.commonStocksWithoutWeight),
    largest: list(values.largestCommonStocks).map((stock) => {
      const { name, isin, firstWeightPercent, secondWeightPercent } = object(stock);
      return {
        name: optionalText(name),
        isin: text(isin),
        firstPercent: percent(firstWeightPercent),
        secondPercent: percent(secondWeightPercent),
      };
    }),
  };
}
