/** Types and checks for the contributions endpoint in docs/API_DOCUMENTATION.md. */
import {
  count,
  list,
  object,
  oneOf,
  optionalText,
  parseOrigin,
  type DataOrigin,
} from '@/lib/parse';
import {
  decimal,
  moment,
  optionalPercent,
  parseEstimate,
  percent,
  type FundEstimate,
} from './estimate-data';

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
const REASONS = ['ESTIMATE_UNAVAILABLE', 'ESTIMATE_WITHHELD', 'NOT_RECONCILED'] as const;

export type HoldingProblem = (typeof PROBLEMS)[number];
export type NoContributionsReason = (typeof REASONS)[number];

interface Share {
  /** Its place in the list, because names and ISINs can be missing. */
  id: number;
  name: string | null;
  isin: string | null;
  symbol: string | null;
  /** As in the portfolio. */
  disclosedPercent: string | null;
  /** The weight that was used, moved to the previous close. */
  weightPercent: string | null;
  price: string | null;
  priceAt: Date | null;
}

/** One share with a usable price. */
export interface ShareContribution extends Share {
  weightPercent: string;
  previousClose: string;
  changePercent: string;
  /** In percentage points of the fund. */
  contributionPercent: string;
}

export interface MissingShare extends Share {
  problem: HoldingProblem;
}

/** The contributions of the shares of one industry, added up. */
export interface IndustryContribution {
  /** Null for shares whose industry is not given. */
  name: string | null;
  priced: number;
  unpriced: number;
  weightPercent: string;
  pricedWeightPercent: string;
  /** Null when none of its shares has a usable price. */
  contributionPercent: string | null;
  /** The average of its shares. Null when too few of them have a usable price. */
  changePercent: string | null;
}

/** The parts of an estimated movement, in percentage points of the fund. Text, as the API sends them. */
export interface ContributionParts {
  /** The largest rises and falls, each the largest first. */
  topPositive: readonly ShareContribution[];
  topNegative: readonly ShareContribution[];
  /** The other shares with a price. */
  others: { holdings: number; contributionPercent: string };
  /** For the shares without a usable price. */
  assumedPercent: string;
  /** What each of them is assumed to have done. */
  assumedChangePercent: string;
  missingWeightPercent: string;
  totalPercent: string;
  /** Every share with a price, from the largest rise to the largest fall. */
  all: readonly ShareContribution[];
  /** From the largest rise to the largest fall. Null when too few shares have an industry. */
  industries: readonly IndustryContribution[] | null;
}

export interface Contributions extends DataOrigin {
  estimate: FundEstimate;
  /** A reason instead when they are not shown. */
  parts: ContributionParts | NoContributionsReason;
  /** Shares without a usable price, the largest weight first. */
  missing: readonly MissingShare[];
}

export function parseContributions(body: unknown): Contributions {
  const { data, meta } = object(body);
  const values = object(data);
  return {
    estimate: parseEstimate(values.estimate),
    parts: oneOf(REASONS, values.unavailableReason) ?? parseParts(values),
    missing: list(values.missing).map(parseMissing),
    ...parseOrigin(meta),
  };
}

function parseParts(values: Record<string, unknown>): ContributionParts {
  const totals = object(values.totals);
  const others = object(values.others);
  if (typeof others.holdings !== 'number') throw new Error('others.holdings is missing');
  return {
    topPositive: list(values.topPositive).map(parseContribution),
    topNegative: list(values.topNegative).map(parseContribution),
    others: {
      holdings: others.holdings,
      contributionPercent: percent(others.contributionPercent),
    },
    assumedPercent: percent(totals.assumedPercent),
    assumedChangePercent: percent(totals.assumedChangePercent),
    missingWeightPercent: percent(totals.missingWeightPercent),
    totalPercent: percent(totals.totalPercent),
    all: list(values.contributions).map(parseContribution),
    industries:
      values.industriesComplete === true ? list(values.industries).map(parseIndustry) : null,
  };
}

function parseIndustry(item: unknown): IndustryContribution {
  const values = object(item);
  return {
    name: optionalText(values.name),
    priced: count(values.pricedHoldings),
    unpriced: count(values.unpricedHoldings),
    weightPercent: percent(values.weightPercent),
    pricedWeightPercent: percent(values.pricedWeightPercent),
    contributionPercent: optionalPercent(values.contributionPercent),
    changePercent: optionalPercent(values.changePercent),
  };
}

function parseContribution(item: unknown, id: number): ShareContribution {
  const { weightPercent, previousClose, changePercent, contributionPercent, problem } =
    object(item);
  if (problem !== null) throw new Error('A share with a problem has no contribution');
  return {
    ...parseShare(item, id),
    weightPercent: percent(weightPercent),
    previousClose: decimal(previousClose),
    changePercent: percent(changePercent),
    contributionPercent: percent(contributionPercent),
  };
}

function parseMissing(item: unknown, id: number): MissingShare {
  const problem = oneOf(PROBLEMS, object(item).problem);
  if (problem === null) throw new Error('A missing share needs a reason');
  return { ...parseShare(item, id), problem };
}

function parseShare(item: unknown, id: number): Share {
  const { name, isin, symbol, disclosedWeightPercent, weightPercent, price, priceAt } =
    object(item);
  return {
    id,
    name: optionalText(name),
    isin: optionalText(isin),
    symbol: optionalText(symbol),
    disclosedPercent: optionalPercent(disclosedWeightPercent),
    weightPercent: optionalPercent(weightPercent),
    price: price === null ? null : decimal(price),
    priceAt: priceAt === null ? null : moment(priceAt),
  };
}
