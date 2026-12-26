/** Types and checks for the indicative NAV endpoints in docs/API_DOCUMENTATION.md. */
import { list, object, oneOf, optionalText, parseOrigin, text, type DataOrigin } from '@/lib/parse';

const UNAVAILABLE = [
  'CATEGORY_NOT_SUPPORTED',
  'NOT_CALCULATED',
  'NOT_PERMITTED',
  'NOT_RELEASED',
] as const;
const WITHHELD = [
  'NOT_OPEN_ENDED',
  'FUND_ENDED',
  'NO_PORTFOLIO',
  'PORTFOLIO_TOO_OLD',
  'TOO_LITTLE_EQUITY',
  'TOO_MUCH_FOREIGN_EQUITY',
  'TOO_MANY_DERIVATIVES',
  'TOO_MUCH_UNCLASSIFIED',
  'CORPORATE_ACTIONS_UNKNOWN',
  'LOW_COVERAGE',
] as const;
const ONLY_PERCENT = [
  'NO_NAV_OF_PREVIOUS_DAY',
  'NAV_NOT_PERMITTED',
  'PAYOUT_DATA_MISSING',
  'OPTION_NOT_SUPPORTED',
] as const;
const STATUSES = ['COMPLETE', 'PARTIAL', 'WITHHELD', 'UNAVAILABLE'] as const;
const PROBLEMS = [
  'NO_WEIGHT',
  'NO_ISIN',
  'NOT_LISTED',
  'AMBIGUOUS_ISIN',
  'CORPORATE_ACTION',
  'NO_PRICE',
  'STALE_PRICE',
  'NO_PREVIOUS_CLOSE',
  'NO_DISCLOSURE_CLOSE',
  'LARGE_MOVE',
] as const;

export type UnavailableReason = (typeof UNAVAILABLE)[number];
export type WithheldReason = (typeof WITHHELD)[number];
export type OnlyPercentReason = (typeof ONLY_PERCENT)[number];
export type HoldingProblem = (typeof PROBLEMS)[number];

/** What an estimate is based on. Percentages stay decimal text, as the API sends them. */
export interface EstimateBasis {
  tradeDate: string;
  /** The newest price time of the source. */
  valuationAt: Date;
  calculatedAt: Date;
  freshness: 'CURRENT' | 'DELAYED' | 'STALE';
  sessionEnded: boolean;
  priceDelayMinutes: number;
  /** Null when no price was used. */
  oldestPriceAt: Date | null;
  newestPriceAt: Date | null;
  portfolioDate: string | null;
  weightBasis: 'UPDATED' | 'DISCLOSED' | null;
  coveragePercent: string | null;
  equityPercent: string | null;
  cashPercent: string | null;
  otherPercent: string | null;
}

/** An estimate, which is never official. Its values have other names than those of an official NAV. */
export interface CalculatedEstimate {
  schemeCode: string;
  method: string;
  status: 'COMPLETE' | 'PARTIAL';
  basis: EstimateBasis;
  /** Since the previous close. */
  changePercent: string;
  /** The part of the change that is assumed for shares without a usable price. */
  assumedPercent: string;
  /** Null when there is only a percentage. */
  rupees: { estimate: string; officialNav: string; officialNavDate: string } | null;
  onlyPercent: OnlyPercentReason | null;
}

export type FundEstimate =
  | CalculatedEstimate
  | {
      schemeCode: string;
      method: string;
      status: 'WITHHELD';
      basis: EstimateBasis;
      reason: WithheldReason;
    }
  | { schemeCode: string; method: string; status: 'UNAVAILABLE'; reason: UnavailableReason };

/** One domestic share of the portfolio. */
export interface EstimatedHolding {
  /** Its place in the list, because names and ISINs can be missing. */
  id: number;
  name: string | null;
  isin: string | null;
  symbol: string | null;
  weightPercent: string | null;
  price: string | null;
  priceAt: Date | null;
  changePercent: string | null;
  /** In percentage points of the fund. Null with a problem. */
  contributionPercent: string | null;
  problem: HoldingProblem | null;
}

export interface EstimateDetail extends DataOrigin {
  estimate: FundEstimate;
  holdings: readonly EstimatedHolding[];
}

export interface EstimateList extends DataOrigin {
  estimates: readonly FundEstimate[];
}

export interface EstimatePoint {
  valuationAt: string;
  /** Null when the estimate was withheld. */
  changePercent: string | null;
  coveragePercent: string | null;
}

export interface EstimateDay extends DataOrigin {
  tradeDate: string | null;
  /** Oldest first. */
  points: readonly EstimatePoint[];
}

export function parseEstimateDetail(body: unknown): EstimateDetail {
  const { data, meta } = object(body);
  const { estimate, holdings } = object(data);
  return {
    estimate: parseEstimate(estimate),
    holdings: list(holdings).map(parseHolding),
    ...parseOrigin(meta),
  };
}

export function parseEstimates(body: unknown): EstimateList {
  const { data, meta } = object(body);
  return { estimates: list(data).map(parseEstimate), ...parseOrigin(meta) };
}

export function parseEstimateDay(body: unknown): EstimateDay {
  const { data, meta } = object(body);
  const { tradeDate, estimates } = object(data);
  return {
    tradeDate: optionalText(tradeDate),
    points: list(estimates).map((item) => {
      const { valuationAt, status, changePercent, coveragePercent } = object(item);
      return {
        valuationAt: moment(valuationAt).toISOString(),
        changePercent: status === 'WITHHELD' ? null : percent(changePercent),
        coveragePercent: optionalPercent(coveragePercent),
      };
    }),
    ...parseOrigin(meta),
  };
}

function parseEstimate(item: unknown): FundEstimate {
  const values = object(item);
  const schemeCode = text(values.schemeCode);
  const method = text(values.methodologyVersion);
  const status = required(oneOf(STATUSES, values.status));
  if (status === 'UNAVAILABLE') {
    return { schemeCode, method, status, reason: required(oneOf(UNAVAILABLE, values.reason)) };
  }
  const basis = parseBasis(values.basis);
  if (status === 'WITHHELD') {
    return { schemeCode, method, status, basis, reason: required(oneOf(WITHHELD, values.reason)) };
  }
  const { changePercent, assumedPercent } = object(values.estimatedMovement);
  return {
    schemeCode,
    method,
    status,
    basis,
    changePercent: percent(changePercent),
    assumedPercent: percent(assumedPercent),
    rupees: values.indicativeNav === null ? null : parseRupees(values),
    onlyPercent: oneOf(ONLY_PERCENT, values.indicativeNavUnavailableReason),
  };
}

function parseRupees({ indicativeNav, officialNav }: Record<string, unknown>) {
  const { currency, value } = object(indicativeNav);
  if (currency !== 'INR') throw new Error('Expected a value in INR');
  const base = object(officialNav);
  return {
    estimate: decimal(value),
    officialNav: decimal(base.value),
    officialNavDate: day(base.navDate),
  };
}

function parseBasis(item: unknown): EstimateBasis {
  const values = object(item);
  const { priceDelayMinutes, oldestPriceAt, newestPriceAt, portfolioDate } = values;
  if (typeof priceDelayMinutes !== 'number') throw new Error('priceDelayMinutes is missing');
  return {
    tradeDate: day(values.tradeDate),
    valuationAt: moment(values.valuationAt),
    calculatedAt: moment(values.calculatedAt),
    freshness: required(oneOf(['CURRENT', 'DELAYED', 'STALE'], values.freshness)),
    sessionEnded: values.sessionEnded === true,
    priceDelayMinutes,
    oldestPriceAt: oldestPriceAt === null ? null : moment(oldestPriceAt),
    newestPriceAt: newestPriceAt === null ? null : moment(newestPriceAt),
    portfolioDate: portfolioDate === null ? null : day(portfolioDate),
    weightBasis: oneOf(['UPDATED', 'DISCLOSED'], values.weightBasis),
    coveragePercent: optionalPercent(values.coveragePercent),
    equityPercent: optionalPercent(values.equityPercent),
    cashPercent: optionalPercent(values.cashPercent),
    otherPercent: optionalPercent(values.otherPercent),
  };
}

function parseHolding(item: unknown, id: number): EstimatedHolding {
  const { name, isin, symbol, weightPercent, price, priceAt, ...rest } = object(item);
  const problem = oneOf(PROBLEMS, rest.problem);
  return {
    id,
    name: optionalText(name),
    isin: optionalText(isin),
    symbol: optionalText(symbol),
    weightPercent: optionalPercent(weightPercent),
    price: price === null ? null : decimal(price),
    priceAt: priceAt === null ? null : moment(priceAt),
    // Without a problem both are needed. A missing one must not look like no change.
    changePercent: problem ? optionalPercent(rest.changePercent) : percent(rest.changePercent),
    contributionPercent: problem ? null : percent(rest.contributionPercent),
    problem,
  };
}

function required<T>(value: T | null): T {
  if (value === null) throw new Error('A value is missing');
  return value;
}

function decimal(value: unknown): string {
  if (!/^\d+(\.\d+)?$/.test(text(value))) throw new Error('Expected a decimal number');
  return text(value);
}

function percent(value: unknown): string {
  if (!/^-?\d+\.\d+$/.test(text(value))) throw new Error('Expected a percentage');
  return text(value);
}

const optionalPercent = (value: unknown) => (value === null ? null : percent(value));

function day(value: unknown): string {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(text(value))) throw new Error('Expected a day');
  return text(value);
}

function moment(value: unknown): Date {
  const time = new Date(text(value));
  if (Number.isNaN(time.getTime())) throw new Error('Expected a time');
  return time;
}
