/** Types and checks for the holdings endpoints in docs/API_DOCUMENTATION.md. */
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

export const ASSET_CLASSES = [
  'EQUITY',
  'FOREIGN_EQUITY',
  'DEBT',
  'MONEY_MARKET',
  'DERIVATIVE',
  'MUTUAL_FUND',
  'REIT_INVIT',
  'CASH',
  'OTHER',
] as const;
const STOCK_MATCHES = [
  'MATCHED',
  'UNMATCHED',
  'AMBIGUOUS',
  'NO_ISIN',
  'INVALID_ISIN',
  'NOT_CHECKED',
  'NOT_APPLICABLE',
] as const;
const REASONS = ['AMC_NOT_COVERED', 'NOT_PERMITTED', 'NOT_RECEIVED'] as const;

export type AssetClass = (typeof ASSET_CLASSES)[number];
export type StockMatch = (typeof STOCK_MATCHES)[number];
export type HoldingsUnavailable = (typeof REASONS)[number];

/** A portfolio that the fund house published for one past day. */
export interface Disclosure {
  asOfDate: string;
  publishedOn: string | null;
  receivedAt: Date;
  sourceUrl: string | null;
  revised: boolean;
  holdingCount: number;
  statedTotalPercent: string | null;
}

/** Amounts stay decimal text, as the API sends them. */
export interface Holding {
  /** The place in the response. Names and ISINs can repeat. */
  id: number;
  name: string | null;
  isin: string | null;
  /** As in the source, also when it is not a valid ISIN. */
  statedIsin: string | null;
  assetClass: AssetClass | null;
  industry: string | null;
  rating: string | null;
  quantity: string | null;
  /** Rupees. */
  marketValue: string | null;
  weightPercent: string | null;
  weightText: string | null;
  stockMatch: StockMatch;
  symbol: string | null;
}

export interface WeightShare<Name = string> {
  /** Null for lines without a known name. */
  name: Name | null;
  weightPercent: string;
  holdings: number;
}

export interface PortfolioSummary {
  totalPercent: string;
  assetClasses: readonly WeightShare<AssetClass>[];
  industries: readonly WeightShare[];
}

export interface Portfolio extends DataOrigin {
  disclosure: Disclosure | null;
  unavailable: HoldingsUnavailable | null;
  latestAsOfDate: string | null;
  ageDays: number | null;
  overdue: boolean;
  /** Null when the source does not allow calculations. */
  summary: PortfolioSummary | null;
  holdings: readonly Holding[];
}

export interface DisclosureHistory {
  /** Newest first. */
  disclosures: readonly Disclosure[];
  total: number;
}

export function parsePortfolio(body: unknown): Portfolio {
  const { data, meta } = object(body);
  const portfolio = object(data);
  const disclosure =
    portfolio.disclosure === null ? null : parseDisclosure(object(portfolio.disclosure));
  const unavailable = oneOf(REASONS, portfolio.unavailableReason);
  if ((disclosure === null) !== (unavailable !== null)) {
    throw new Error('Expected either a portfolio or a reason');
  }
  return {
    disclosure,
    unavailable,
    latestAsOfDate: optionalText(portfolio.latestAsOfDate),
    ageDays: portfolio.ageDays === null ? null : number(portfolio.ageDays),
    overdue: flag(portfolio.overdue),
    summary: portfolio.summary === null ? null : parseSummary(object(portfolio.summary)),
    holdings: list(portfolio.holdings).map(parseHolding),
    ...parseOrigin(meta),
  };
}

export function parseDisclosureHistory(body: unknown): DisclosureHistory {
  const { data, page } = object(body);
  return {
    disclosures: list(data).map((item) => parseDisclosure(object(item))),
    total: parseTotal(page),
  };
}

export function parseDisclosure(disclosure: Record<string, unknown>): Disclosure {
  const receivedAt = new Date(text(disclosure.receivedAt));
  if (Number.isNaN(receivedAt.getTime())) throw new Error('receivedAt is not a time');
  const sourceUrl = optionalText(disclosure.sourceUrl);
  if (sourceUrl && !sourceUrl.startsWith('https://')) throw new Error('sourceUrl is not https');
  return {
    asOfDate: text(disclosure.asOfDate),
    publishedOn: optionalText(disclosure.publishedOn),
    receivedAt,
    sourceUrl,
    revised: flag(disclosure.revised),
    holdingCount: number(disclosure.holdingCount),
    statedTotalPercent: optionalText(disclosure.statedTotalPercent),
  };
}

function parseSummary(summary: Record<string, unknown>): PortfolioSummary {
  return {
    totalPercent: text(summary.totalPercent),
    assetClasses: list(summary.assetClasses).map((item) =>
      parseShare(item, (name) => oneOf(ASSET_CLASSES, name)),
    ),
    industries: list(summary.industries).map((item) => parseShare(item, optionalText)),
  };
}

function parseShare<Name>(
  value: unknown,
  parseName: (name: unknown) => Name | null,
): WeightShare<Name> {
  const { name, weightPercent, holdings } = object(value);
  return {
    name: parseName(name),
    weightPercent: text(weightPercent),
    holdings: number(holdings),
  };
}

function parseHolding(value: unknown, id: number): Holding {
  const holding = object(value);
  const stockMatch = oneOf(STOCK_MATCHES, holding.stockMatch);
  if (!stockMatch) throw new Error('stockMatch is missing');
  return {
    id,
    name: optionalText(holding.name),
    isin: optionalText(holding.isin),
    statedIsin: optionalText(holding.statedIsin),
    assetClass: oneOf(ASSET_CLASSES, holding.assetClass),
    industry: optionalText(holding.industry),
    rating: optionalText(holding.rating),
    quantity: optionalText(holding.quantity),
    marketValue: optionalText(holding.marketValue),
    weightPercent: optionalText(holding.weightPercent),
    weightText: optionalText(holding.weightText),
    stockMatch,
    symbol: optionalText(holding.symbol),
  };
}

function number(value: unknown): number {
  if (typeof value !== 'number') throw new Error('Expected a number');
  return value;
}

function flag(value: unknown): boolean {
  if (typeof value !== 'boolean') throw new Error('Expected true or false');
  return value;
}
