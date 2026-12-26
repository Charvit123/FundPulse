/** Types and checks for the overlap endpoint in docs/API_DOCUMENTATION.md. */
import {
  NO_OVERLAP,
  NO_PORTFOLIO,
  parseWeight,
  type OverlapUnavailable,
  type PortfolioUnavailable,
  type Weight,
} from '@/features/comparison/comparison-data';
import { parsePlan, type FundPlan } from '@/features/funds/fund-data';
import {
  count,
  day,
  list,
  object,
  oneOf,
  optionalPercent,
  optionalText,
  parseOrigin,
  percent,
  text,
  type DataOrigin,
} from '@/lib/parse';
import { parseEvents, type SecurityEvent } from '@/lib/security-event';

const WARNINGS = ['DIFFERENT_PORTFOLIO_DATES', 'DIFFERENT_INDUSTRY_NAMES', 'SAME_FUND'] as const;
export type OverlapWarning = (typeof WARNINGS)[number];

/** Percentages are of net assets and stay decimal text, as the API sends them. */
export interface OverlapPortfolio {
  asOfDate: string;
  ageDays: number;
  overdue: boolean;
  securities: number;
  holdingsWithoutWeight: number;
  /** Null when no holding has a weight. */
  largestPercent: string | null;
  topFivePercent: string | null;
  topTenPercent: string | null;
  equityWithoutIsinPercent: string;
  industries: readonly Weight[];
}

export interface OverlapFund extends FundPlan {
  name: string;
  amcName: string;
  categoryName: string | null;
  /** Closed or merged into another fund. */
  ended: boolean;
  /** The reason when there is no portfolio. */
  portfolio: OverlapPortfolio | PortfolioUnavailable;
}

/** Something that both funds of a pair have. */
export interface SharedWeight {
  key: string;
  name: string;
  firstPercent: string;
  secondPercent: string;
  /** The smaller of the two. */
  sharedPercent: string;
}

export interface OverlapPair {
  first: string;
  second: string;
  sameFund: boolean;
  /** Null when unavailable says why. */
  percent: string | null;
  unavailable: OverlapUnavailable | null;
  /** Weight of the common shares in each fund. */
  firstInCommonPercent: string | null;
  secondInCommonPercent: string | null;
  withoutWeight: number;
  /** The largest shared weight first. */
  stocks: readonly SharedWeight[];
  /** Null when a portfolio names no industries. */
  sectorPercent: string | null;
  sectors: readonly SharedWeight[];
}

export interface SharedStock {
  isin: string;
  name: string | null;
  heldBy: number;
  /** By scheme code. Null when it is held without a known weight, and absent when it is not held. */
  weights: ReadonlyMap<string, string | null>;
  events: readonly SecurityEvent[];
}

export interface Overlap extends DataOrigin {
  warnings: readonly OverlapWarning[];
  unknownCodes: readonly string[];
  funds: readonly OverlapFund[];
  pairs: readonly OverlapPair[];
  /** Shares in at least two of the portfolios. */
  sharedStocks: readonly SharedStock[];
}

export function parseOverlap(body: unknown): Overlap {
  const { data, meta } = object(body);
  const { warnings, unknownSchemeCodes, funds, pairs, sharedStocks } = object(data);
  const parsedFunds = list(funds).map(parseFund);
  return {
    warnings: list(warnings).flatMap((warning) => oneOf(WARNINGS, warning) ?? []),
    unknownCodes: list(unknownSchemeCodes).map(text),
    funds: parsedFunds,
    pairs: list(pairs).map(parsePair),
    sharedStocks: list(sharedStocks).map((stock) =>
      parseStock(
        stock,
        parsedFunds.map(({ schemeCode }) => schemeCode),
      ),
    ),
    ...parseOrigin(meta),
  };
}

function parseFund(item: unknown): OverlapFund {
  const { name, amcName, categoryName, ended, portfolio } = object(item);
  return {
    ...parsePlan(item),
    name: text(name),
    amcName: text(amcName),
    categoryName: optionalText(categoryName),
    ended: ended === true,
    portfolio: parsePortfolio(portfolio),
  };
}

function parsePortfolio(item: unknown): OverlapPortfolio | PortfolioUnavailable {
  const values = object(item);
  const unavailable = oneOf(NO_PORTFOLIO, values.unavailableReason);
  if (unavailable) return unavailable;
  return {
    asOfDate: day(values.asOfDate),
    ageDays: count(values.ageDays),
    overdue: values.overdue === true,
    securities: count(values.securities),
    holdingsWithoutWeight: count(values.holdingsWithoutWeight),
    largestPercent: optionalPercent(values.largestPercent),
    topFivePercent: optionalPercent(values.topFivePercent),
    topTenPercent: optionalPercent(values.topTenPercent),
    equityWithoutIsinPercent: percent(values.equityWithoutIsinPercent),
    industries: list(values.industries).map(parseWeight),
  };
}

function parsePair(item: unknown): OverlapPair {
  const values = object(item);
  const unavailable = oneOf(NO_OVERLAP, values.unavailableReason);
  return {
    first: text(values.firstSchemeCode),
    second: text(values.secondSchemeCode),
    sameFund: values.sameFund === true,
    percent: unavailable ? null : percent(values.overlapPercent),
    unavailable,
    firstInCommonPercent: optionalPercent(values.firstInCommonPercent),
    secondInCommonPercent: optionalPercent(values.secondInCommonPercent),
    withoutWeight: count(values.commonStocksWithoutWeight),
    stocks: list(values.commonStocks).map(parseShared),
    sectorPercent: optionalPercent(values.sectorOverlapPercent),
    sectors: list(values.commonSectors).map(parseShared),
  };
}

function parseShared(item: unknown): SharedWeight {
  const { isin, name, firstWeightPercent, secondWeightPercent, sharedPercent } = object(item);
  const key = optionalText(isin) ?? text(name);
  return {
    key,
    name: optionalText(name) ?? key,
    firstPercent: percent(firstWeightPercent),
    secondPercent: percent(secondWeightPercent),
    sharedPercent: percent(sharedPercent),
  };
}

function parseStock(item: unknown, codes: readonly string[]): SharedStock {
  const { isin, name, heldBy, holdings, events } = object(item);
  const cells = list(holdings).map(object);
  if (cells.length !== codes.length) throw new Error('Expected one holding for each fund');
  return {
    isin: text(isin),
    name: optionalText(name),
    heldBy: count(heldBy),
    weights: new Map(
      cells.flatMap(({ held, weightPercent }, index) =>
        held === true ? [[codes[index]!, optionalPercent(weightPercent)] as const] : [],
      ),
    ),
    events: parseEvents(events),
  };
}
