/** Types and checks for the market endpoints in docs/API_DOCUMENTATION.md. */
import { decimal, moment } from '@/features/indicative-nav/estimate-data';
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

const STATES = [
  'BEFORE_OPEN',
  'OPEN',
  'CLOSING_AUCTION',
  'CLOSED',
  'HOLIDAY',
  'WEEKEND',
  'UNKNOWN',
] as const;
const NOTICES = [
  'PRICES_UNAVAILABLE',
  'PRICES_STALE',
  'ESTIMATES_STALE',
  'ESTIMATES_NOT_RELEASED',
  'FUNDS_WITHOUT_ESTIMATE',
  'NAVS_LATE',
  'PORTFOLIOS_OVERDUE',
  'HOLIDAYS_UNKNOWN',
] as const;
const NO_ESTIMATES = [
  'NO_SUPPORTED_FUNDS',
  'NOT_CALCULATED',
  'NOT_PERMITTED',
  'NOT_RELEASED',
] as const;
const DIRECTIONS = ['MOSTLY_UP', 'MOSTLY_DOWN', 'MOSTLY_UNCHANGED', 'MIXED'] as const;
const FRESHNESS = ['CURRENT', 'DELAYED', 'STALE'] as const;
export const CATEGORY_PERIODS = ['1W', '1M', '3M', '6M', '1Y', '3Y', '5Y', '10Y'] as const;

export type SessionState = (typeof STATES)[number];
export type NoticeKind = (typeof NOTICES)[number];
export type NoEstimates = (typeof NO_ESTIMATES)[number];
export type Direction = (typeof DIRECTIONS)[number];
export type CategoryPeriod = (typeof CATEGORY_PERIODS)[number];

export interface MarketSession {
  /** Today in India. */
  date: string;
  state: SessionState;
  /** Null when the market does not open on the date. The closing auction runs from `closesAt` to `endsAt`. */
  hours: { opensAt: Date; closesAt: Date; endsAt: Date } | null;
  holiday: string | null;
  next: { date: string; opensAt: Date } | null;
}

export interface OverviewNotice {
  kind: NoticeKind;
  funds: number | null;
}

export interface MarketBasis {
  tradeDate: string;
  valuationAt: Date;
  calculatedAt: Date;
  freshness: (typeof FRESHNESS)[number];
  sessionEnded: boolean;
  priceDelayMinutes: number;
  /** These four are null when every estimate is withheld. */
  lowestCoveragePercent: string | null;
  medianCoveragePercent: string | null;
  oldestPortfolioDate: string | null;
  newestPortfolioDate: string | null;
}

/** A fund with an estimate, which is never official. */
export interface Mover {
  schemeCode: string;
  name: string;
  amcName: string;
  categoryCode: string;
  categoryName: string;
  changePercent: string;
  coveragePercent: string;
  complete: boolean;
  portfolioDate: string;
  /** Its movement during the day, oldest first. Null where it had no estimate. */
  course: readonly (string | null)[];
}

export interface Movers {
  rises: readonly Mover[];
  falls: readonly Mover[];
}

export interface MedianPoint {
  valuationAt: string;
  changePercent: string;
  funds: number;
}

export interface SectorMovement {
  name: string;
  funds: number;
  averageWeightPercent: string;
  /** Null when too few of its shares have a usable price. */
  changePercent: string | null;
}

export interface FundCounts {
  total: number;
  up: number;
  down: number;
  unchanged: number;
  withoutEstimate: number;
}

export interface MarketEstimates extends Movers {
  demo: boolean;
  basis: MarketBasis;
  funds: FundCounts;
  /** Numbers of funds by reason code. */
  missing: readonly { reason: string; funds: number }[];
  /** Null, like the median, when every estimate is withheld. */
  direction: Direction | null;
  medianPercent: string | null;
  day: readonly MedianPoint[];
  sectors: { funds: number; fundsWithoutSectors: number; list: readonly SectorMovement[] };
}

export interface CategoryPeriodReturn {
  period: CategoryPeriod;
  annualised: boolean;
  /** Null when no fund has a return over the period. */
  medianPercent: string | null;
  funds: number;
  fundsWithLargeNavChange: number;
}

export interface CategoryReturns {
  code: string;
  group: string | null;
  name: string;
  funds: number;
  periods: readonly CategoryPeriodReturn[];
}

export interface IndexLevel {
  name: string;
  date: string;
  level: string;
  previousDate: string | null;
  changePercent: string | null;
}

export interface Freshness {
  prices: {
    demo: boolean;
    source: string | null;
    delayMinutes: number | null;
    status: (typeof FRESHNESS)[number] | 'UNAVAILABLE';
    pricesAsOf: Date | null;
  };
  officialNavs: {
    newest: string | null;
    expected: string | null;
    upToDate: number;
    late: number;
    missing: number;
  };
  portfolios: {
    newest: string | null;
    oldest: string | null;
    disclosed: number;
    overdue: number;
    missing: number;
  };
}

export interface MarketOverview extends DataOrigin {
  createdAt: Date;
  session: MarketSession;
  notices: readonly OverviewNotice[];
  /** Model estimates, or why there are none. */
  estimates: MarketEstimates | NoEstimates;
  /** Past returns from official NAVs, or why there are none. */
  categories:
    | { demo: boolean; endDate: string; list: readonly CategoryReturns[] }
    | 'NO_NAV'
    | 'NOT_PERMITTED';
  /** Closing levels. Empty as long as no source of index levels is approved. */
  indices: { demo: boolean; list: readonly IndexLevel[] };
  freshness: Freshness;
}

export interface CategoryMovers extends Movers {
  /** Funds of the category with an estimate. */
  funds: number;
  /** Prices of the estimates go up to this time. Null without any estimate. */
  valuationAt: Date | null;
}

export function parseOverview(body: unknown): MarketOverview {
  const { data, meta } = object(body);
  const values = object(data);
  return {
    createdAt: moment(values.createdAt),
    session: parseSession(values.session),
    notices: list(values.notices).map((item) => {
      const { kind, funds } = object(item);
      return { kind: required(oneOf(NOTICES, kind)), funds: optionalCount(funds) };
    }),
    estimates: parseEstimates(values.estimates),
    categories: parseCategories(values.categories),
    indices: parseIndices(values.indices),
    freshness: parseFreshness(values.freshness),
    ...parseOrigin(meta),
  };
}

export function parseCategoryMovers(body: unknown): CategoryMovers {
  const values = object(object(body).data);
  const { basis, funds } = values;
  return {
    funds: count(funds),
    valuationAt: basis === null ? null : moment(object(basis).valuationAt),
    ...parseMovers(values),
  };
}

function parseSession(item: unknown): MarketSession {
  const { date, state, opensAt, closesAt, endsAt, holiday, next } = object(item);
  return {
    date: day(date),
    state: required(oneOf(STATES, state)),
    hours:
      opensAt === null
        ? null
        : { opensAt: moment(opensAt), closesAt: moment(closesAt), endsAt: moment(endsAt) },
    holiday: optionalText(holiday),
    next: next === null ? null : parseNext(next),
  };
}

function parseNext(item: unknown) {
  const { date, opensAt } = object(item);
  return { date: day(date), opensAt: moment(opensAt) };
}

function parseEstimates(item: unknown): MarketEstimates | NoEstimates {
  const values = object(item);
  const reason = oneOf(NO_ESTIMATES, values.unavailableReason);
  if (reason) return reason;
  const funds = object(values.funds);
  const sectors = object(values.sectors);
  return {
    demo: flag(values.demo),
    basis: parseBasis(values.basis),
    funds: {
      total: count(funds.total),
      up: count(funds.up),
      down: count(funds.down),
      unchanged: count(funds.unchanged),
      withoutEstimate: count(funds.withoutEstimate),
    },
    missing: list(values.withoutEstimate).map((entry) => {
      const missing = object(entry);
      return { reason: text(missing.reason), funds: count(missing.funds) };
    }),
    direction: oneOf(DIRECTIONS, values.direction),
    medianPercent: optionalPercent(values.medianChangePercent),
    day: list(values.day).map((entry) => {
      const point = object(entry);
      return {
        valuationAt: moment(point.valuationAt).toISOString(),
        changePercent: percent(point.medianChangePercent),
        funds: count(point.funds),
      };
    }),
    ...parseMovers(values),
    sectors: {
      funds: count(sectors.funds),
      fundsWithoutSectors: count(sectors.fundsWithoutSectors),
      list: list(sectors.sectors).map((entry) => {
        const sector = object(entry);
        return {
          name: text(sector.name),
          funds: count(sector.funds),
          averageWeightPercent: percent(sector.averageWeightPercent),
          changePercent: optionalPercent(sector.changePercent),
        };
      }),
    },
  };
}

function parseBasis(item: unknown): MarketBasis {
  const values = object(item);
  return {
    tradeDate: day(values.tradeDate),
    valuationAt: moment(values.valuationAt),
    calculatedAt: moment(values.calculatedAt),
    freshness: required(oneOf(FRESHNESS, values.freshness)),
    sessionEnded: flag(values.sessionEnded),
    priceDelayMinutes: count(values.priceDelayMinutes),
    lowestCoveragePercent: optionalPercent(values.lowestCoveragePercent),
    medianCoveragePercent: optionalPercent(values.medianCoveragePercent),
    oldestPortfolioDate: optionalDay(values.oldestPortfolioDate),
    newestPortfolioDate: optionalDay(values.newestPortfolioDate),
  };
}

const parseMovers = (values: Record<string, unknown>): Movers => ({
  rises: list(values.rises).map(parseMover),
  falls: list(values.falls).map(parseMover),
});

function parseMover(item: unknown): Mover {
  const values = object(item);
  return {
    schemeCode: text(values.schemeCode),
    name: text(values.name),
    amcName: text(values.amcName),
    categoryCode: text(values.categoryCode),
    categoryName: text(values.categoryName),
    changePercent: percent(values.changePercent),
    coveragePercent: percent(values.coveragePercent),
    complete: flag(values.complete),
    portfolioDate: day(values.portfolioDate),
    course: list(values.dayChangePercents).map(optionalPercent),
  };
}

function parseCategories(item: unknown): MarketOverview['categories'] {
  const values = object(item);
  const reason = optionalText(values.unavailableReason);
  if (reason) return reason === 'NOT_PERMITTED' ? reason : 'NO_NAV';
  return {
    demo: flag(values.demo),
    endDate: day(values.endDate),
    list: list(values.categories).map((entry) => {
      const category = object(entry);
      return {
        code: text(category.code),
        group: optionalText(category.group),
        name: text(category.name),
        funds: count(category.funds),
        periods: list(category.periods).map((part) => {
          const period = object(part);
          return {
            period: required(oneOf(CATEGORY_PERIODS, period.period)),
            annualised: flag(period.annualised),
            medianPercent: optionalPercent(period.medianReturnPercent),
            funds: count(period.funds),
            fundsWithLargeNavChange: count(period.fundsWithLargeNavChange),
          };
        }),
      };
    }),
  };
}

function parseIndices(item: unknown): MarketOverview['indices'] {
  const { demo, indices } = object(item);
  return {
    demo: flag(demo),
    list: list(indices).map((entry) => {
      const index = object(entry);
      return {
        name: text(index.name),
        date: day(index.date),
        level: decimal(index.level),
        previousDate: optionalDay(index.previousDate),
        changePercent: optionalPercent(index.changePercent),
      };
    }),
  };
}

function parseFreshness(item: unknown): Freshness {
  const { prices, officialNavs, portfolios } = object(item);
  const price = object(prices);
  const nav = object(officialNavs);
  const portfolio = object(portfolios);
  return {
    prices: {
      demo: flag(price.demo),
      source: optionalText(price.source),
      delayMinutes: optionalCount(price.delayMinutes),
      status: required(oneOf([...FRESHNESS, 'UNAVAILABLE'] as const, price.status)),
      pricesAsOf: price.pricesAsOf === null ? null : moment(price.pricesAsOf),
    },
    officialNavs: {
      newest: optionalDay(nav.newest),
      expected: optionalDay(nav.expected),
      upToDate: count(nav.upToDate),
      late: count(nav.late),
      missing: count(nav.missing),
    },
    portfolios: {
      newest: optionalDay(portfolio.newest),
      oldest: optionalDay(portfolio.oldest),
      disclosed: count(portfolio.disclosed),
      overdue: count(portfolio.overdue),
      missing: count(portfolio.missing),
    },
  };
}

const optionalCount = (value: unknown): number | null => (value === null ? null : count(value));

function flag(value: unknown): boolean {
  if (typeof value !== 'boolean') throw new Error('Expected true or false');
  return value;
}

function required<T>(value: T | null): T {
  if (value === null) throw new Error('A value is missing');
  return value;
}
