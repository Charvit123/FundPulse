/** Types and checks for the sector endpoints in docs/API_DOCUMENTATION.md. */
import { NO_PORTFOLIO, type PortfolioUnavailable } from '@/features/comparison/comparison-data';
import { parsePlan, type FundPlan } from '@/features/funds/fund-data';
import { CHANGES, type WeightChange } from '@/features/holdings/changes-data';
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

const WARNINGS = ['DIFFERENT_PORTFOLIO_DATES', 'DIFFERENT_INDUSTRY_NAMES', 'SAME_FUND'] as const;
const NO_CONCENTRATION = ['NO_SHARES', 'INDUSTRIES_INCOMPLETE'] as const;

export type SectorWarning = (typeof WARNINGS)[number];
export type NoConcentration = (typeof NO_CONCENTRATION)[number];

export interface Concentration {
  /** Number of sectors with a name. */
  sectors: number;
  largestName: string;
  largestPercent: string;
  topThreePercent: string;
}

/** Percentages are of net assets and stay decimal text, as the API sends them. */
export interface SectorPortfolio {
  asOfDate: string;
  ageDays: number;
  overdue: boolean;
  /** Weight of all Indian and foreign shares. */
  sharesPercent: string;
  /** Weight of the shares without a sector. */
  unnamedPercent: string;
  sharesWithoutWeight: number;
  /** The reason when it is not shown. */
  concentration: Concentration | NoConcentration;
}

export interface FundSector {
  /** Null for shares whose sector is not given. */
  name: string | null;
  /** Null when the latest portfolio does not name the sector, which does not mean 0%. */
  weightPercent: string | null;
  /** Null without an earlier portfolio. */
  change: WeightChange | null;
}

export interface FundSectors extends DataOrigin {
  /** The reason when there is no portfolio. */
  portfolio: SectorPortfolio | PortfolioUnavailable;
  earlierDate: string | null;
  /** The largest first. */
  sectors: readonly FundSector[];
}

export interface SectorFund extends FundPlan {
  name: string;
  amcName: string;
  categoryName: string | null;
  /** Closed or merged into another fund. */
  ended: boolean;
  portfolio: SectorPortfolio | PortfolioUnavailable;
}

export interface SectorRow {
  name: string;
  /** By scheme code. Absent when the fund's portfolio does not name the sector. */
  weights: ReadonlyMap<string, string>;
  /** Percentage points. Null unless every portfolio names the sector. */
  spread: string | null;
}

export interface SectorComparison extends DataOrigin {
  warnings: readonly SectorWarning[];
  unknownCodes: readonly string[];
  funds: readonly SectorFund[];
  sectors: readonly SectorRow[];
}

export function parseFundSectors(body: unknown): FundSectors {
  const { data, meta } = object(body);
  const { portfolio, earlierAsOfDate, sectors } = object(data);
  return {
    portfolio: parsePortfolio(portfolio),
    earlierDate: optionalDay(earlierAsOfDate),
    sectors: list(sectors).map(parseSector),
    ...parseOrigin(meta),
  };
}

export function parseSectorComparison(body: unknown): SectorComparison {
  const { data, meta } = object(body);
  const { warnings, unknownSchemeCodes, funds, sectors } = object(data);
  const parsedFunds = list(funds).map(parseFund);
  const codes = parsedFunds.map(({ schemeCode }) => schemeCode);
  return {
    warnings: list(warnings).flatMap((warning) => oneOf(WARNINGS, warning) ?? []),
    unknownCodes: list(unknownSchemeCodes).map(text),
    funds: parsedFunds,
    sectors: list(sectors).map((row) => parseRow(row, codes)),
    ...parseOrigin(meta),
  };
}

function parseFund(item: unknown): SectorFund {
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

function parsePortfolio(item: unknown): SectorPortfolio | PortfolioUnavailable {
  const values = object(item);
  const unavailable = oneOf(NO_PORTFOLIO, values.unavailableReason);
  if (unavailable) return unavailable;
  return {
    asOfDate: day(values.asOfDate),
    ageDays: count(values.ageDays),
    overdue: values.overdue === true,
    sharesPercent: percent(values.sharesPercent),
    unnamedPercent: percent(values.unnamedPercent),
    sharesWithoutWeight: count(values.sharesWithoutWeight),
    concentration:
      oneOf(NO_CONCENTRATION, values.concentrationUnavailableReason) ??
      parseConcentration(values.concentration),
  };
}

function parseConcentration(item: unknown): Concentration {
  const { sectors, largestName, largestPercent, topThreePercent } = object(item);
  return {
    sectors: count(sectors),
    largestName: text(largestName),
    largestPercent: percent(largestPercent),
    topThreePercent: percent(topThreePercent),
  };
}

function parseSector(item: unknown): FundSector {
  const { name, weightPercent, earlierWeightPercent, change, differencePoints } = object(item);
  const later = optionalPercent(weightPercent);
  const kind = oneOf(CHANGES, change);
  return {
    name: optionalText(name),
    weightPercent: later,
    change: kind && {
      change: kind,
      earlierPercent: optionalPercent(earlierWeightPercent),
      laterPercent: later,
      points: optionalPercent(differencePoints),
    },
  };
}

function parseRow(item: unknown, codes: readonly string[]): SectorRow {
  const { name, weightPercents, spreadPoints } = object(item);
  const weights = list(weightPercents).map(optionalPercent);
  if (weights.length !== codes.length) throw new Error('Expected one weight for each fund');
  return {
    name: text(name),
    weights: new Map(
      weights.flatMap((weight, index) =>
        weight === null ? [] : [[codes[index]!, weight] as const],
      ),
    ),
    spread: optionalPercent(spreadPoints),
  };
}
