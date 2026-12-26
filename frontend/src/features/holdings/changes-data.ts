/** Types and checks for the portfolio change endpoint in docs/API_DOCUMENTATION.md. */
import {
  count,
  list,
  object,
  oneOf,
  optionalPercent,
  optionalText,
  parseOrigin,
  text,
  type DataOrigin,
} from '@/lib/parse';
import { parseEvents, type SecurityEvent } from '@/lib/security-event';
import {
  ASSET_CLASSES,
  parseDisclosure,
  type AssetClass,
  type Disclosure,
  type HoldingsUnavailable,
} from './holdings-data';

export const CHANGES = [
  'NEW',
  'REMOVED',
  'INCREASED',
  'DECREASED',
  'UNCHANGED',
  'UNKNOWN',
] as const;
export type Change = (typeof CHANGES)[number];

const QUANTITY_CHANGES = ['MORE', 'FEWER', 'SAME'] as const;
export type QuantityChange = (typeof QUANTITY_CHANGES)[number];

const REASONS = [
  'AMC_NOT_COVERED',
  'NOT_PERMITTED',
  'NOT_RECEIVED',
  'NO_EARLIER_PORTFOLIO',
] as const satisfies readonly (HoldingsUnavailable | 'NO_EARLIER_PORTFOLIO')[];
export type ChangesUnavailable = (typeof REASONS)[number];

/** Weights are percent of net assets and stay decimal text, as the API sends them. */
export interface WeightChange {
  change: Change;
  /** Null when there is no line or no weight on that day. */
  earlierPercent: string | null;
  laterPercent: string | null;
  /** Percentage points. Null unless both weights are known. */
  points: string | null;
}

export interface HoldingChange extends WeightChange {
  isin: string;
  name: string | null;
  /** Only when the earlier file has a clearly different name. */
  earlierName: string | null;
  assetClass: AssetClass | null;
  industry: string | null;
  earlierQuantity: string | null;
  laterQuantity: string | null;
  /** Of the disclosed quantities, not adjusted for splits and bonus issues. */
  quantityChange: QuantityChange | null;
  events: readonly SecurityEvent[];
  /** From the same company code. No source confirms it. */
  possiblySameAs: string | null;
}

export interface GroupChange<Name = string> extends WeightChange {
  /** Null for lines without a known name. */
  name: Name | null;
}

/** A line without a valid ISIN, which cannot be followed from one file to the other. */
export interface UnmatchedLine {
  name: string | null;
  weightPercent: string | null;
}

export interface PortfolioChanges extends DataOrigin {
  /** Null together with a reason. */
  earlier: Disclosure | null;
  later: Disclosure | null;
  unavailable: ChangesUnavailable | null;
  daysBetween: number | null;
  counts: ReadonlyMap<Change, number>;
  holdings: readonly HoldingChange[];
  earlierUnmatched: readonly UnmatchedLine[];
  laterUnmatched: readonly UnmatchedLine[];
  assetClasses: readonly GroupChange<AssetClass>[];
  industries: readonly GroupChange[];
}

export function parseChanges(body: unknown): PortfolioChanges {
  const { data, meta } = object(body);
  const values = object(data);
  const disclosureOf = (value: unknown) => (value === null ? null : parseDisclosure(object(value)));
  const earlier = disclosureOf(values.earlier);
  const later = disclosureOf(values.later);
  const unavailable = oneOf(REASONS, values.unavailableReason);
  if ((unavailable === null) !== (earlier !== null && later !== null)) {
    throw new Error('Expected either two portfolios or a reason');
  }
  return {
    earlier,
    later,
    unavailable,
    daysBetween: values.daysBetween === null ? null : count(values.daysBetween),
    counts: new Map(
      list(values.counts).map((item) => {
        const { change, holdings } = object(item);
        return [parseChange(change), count(holdings)];
      }),
    ),
    holdings: list(values.holdings).map(parseHolding),
    earlierUnmatched: list(values.earlierUnmatched).map(parseUnmatched),
    laterUnmatched: list(values.laterUnmatched).map(parseUnmatched),
    assetClasses: list(values.assetClasses).map((item) => ({
      ...parseWeights(object(item)),
      name: oneOf(ASSET_CLASSES, object(item).name),
    })),
    industries: list(values.industries).map((item) => ({
      ...parseWeights(object(item)),
      name: optionalText(object(item).name),
    })),
    ...parseOrigin(meta),
  };
}

function parseChange(value: unknown): Change {
  const change = oneOf(CHANGES, value);
  if (!change) throw new Error('change is missing');
  return change;
}

function parseWeights(values: Record<string, unknown>): WeightChange {
  return {
    change: parseChange(values.change),
    earlierPercent: optionalPercent(values.earlierWeightPercent),
    laterPercent: optionalPercent(values.laterWeightPercent),
    points: optionalPercent(values.differencePoints),
  };
}

function parseHolding(item: unknown): HoldingChange {
  const values = object(item);
  return {
    ...parseWeights(values),
    isin: text(values.isin),
    name: optionalText(values.name),
    earlierName: optionalText(values.earlierName),
    assetClass: oneOf(ASSET_CLASSES, values.assetClass),
    industry: optionalText(values.industry),
    earlierQuantity: optionalText(values.earlierQuantity),
    laterQuantity: optionalText(values.laterQuantity),
    quantityChange: oneOf(QUANTITY_CHANGES, values.quantityChange),
    events: parseEvents(values.events),
    possiblySameAs: optionalText(values.possiblySameAsIsin),
  };
}

function parseUnmatched(item: unknown): UnmatchedLine {
  const { name, weightPercent } = object(item);
  return { name: optionalText(name), weightPercent: optionalPercent(weightPercent) };
}
