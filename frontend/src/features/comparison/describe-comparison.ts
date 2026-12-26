import { describePlan } from '@/features/funds/describe-fund';
import type { FundPlan } from '@/features/funds/fund-data';
import type { UnavailableReason } from '@/features/performance/performance-data';
import type { ComparedFund, ComparisonWarning, PortfolioUnavailable } from './comparison-data';
import type { Slots } from './comparison-search';

/** What is needed to name a fund and give it its colour. */
export interface FundMark {
  schemeCode: string;
  /** The place in the address, which decides the colour. */
  slot: number;
  /** Tells apart two plans of one fund, which have the same name. */
  shortName: string;
}

export type Placed<Fund> = Fund & FundMark;
export type PlacedFund = Placed<ComparedFund>;

type NamedPlan = FundPlan & { name: string };

/** Adds the plan when the comparison has another plan of a fund with the same name. */
export function nameOf(fund: NamedPlan, all: readonly NamedPlan[]): string {
  const hasTwin = all.some(
    ({ schemeCode, name }) => name === fund.name && schemeCode !== fund.schemeCode,
  );
  return hasTwin ? `${fund.name} (${describePlan(fund)}, ${fund.schemeCode})` : fund.name;
}

/** The funds of an answer in the places of the address. */
export const placeFunds = <Fund extends NamedPlan>(
  slots: Slots,
  funds: readonly Fund[],
): Placed<Fund>[] =>
  slots.flatMap((code, slot) => {
    const fund = funds.find(({ schemeCode }) => schemeCode === code);
    return fund ? [{ ...fund, slot, shortName: nameOf(fund, funds) }] : [];
  });

const barColors = ['bg-series-1', 'bg-series-2', 'bg-series-3', 'bg-series-4', 'bg-series-5'];

export const barColor = (slot: number): string => barColors[slot] ?? 'bg-muted';
export const colorToken = (slot: number): string => `--fp-series-${slot + 1}`;

/** Industry names have their own notice beside the industries. */
export const warningTexts: Record<
  Exclude<ComparisonWarning, 'DIFFERENT_INDUSTRY_NAMES'>,
  string
> = {
  DIFFERENT_CATEGORIES:
    'The funds are from different categories, which hold different things and carry different risks.',
  DIFFERENT_BENCHMARKS: 'The funds state different benchmarks, so they follow different aims.',
  DIFFERENT_PLANS:
    'Direct and Regular plans are mixed. Regular plans include distributor costs, which lowers their returns.',
  DIFFERENT_OPTIONS:
    'Different options are mixed. Payouts lower the NAV of an IDCW option, so its NAV cannot be compared with a Growth option.',
  UNKNOWN_DETAILS:
    'The category, benchmark, plan or option of at least one fund is not known, so it could not be checked.',
  DIFFERENT_NAV_DATES: 'The latest official NAVs are from different days.',
  DIFFERENT_RETURN_DATES:
    'For at least one period, not all funds have a NAV on the same days. Each figure shows its start date.',
  DIFFERENT_HISTORY:
    'Some periods have a return for only some of the funds, because the others have a shorter NAV history here.',
  DIFFERENT_PORTFOLIO_DATES:
    'The portfolios are from different days, so part of any difference can be due to time.',
  SAME_FUND:
    'Two of these are plans of the same fund. They share one portfolio, and only costs and payouts differ.',
};

export const portfolioReasons: Record<PortfolioUnavailable, string> = {
  AMC_NOT_COVERED: 'Fund house not covered',
  NOT_PERMITTED: 'Not permitted by the source',
  NOT_RECEIVED: 'No portfolio received',
};

export const returnReasons: Record<UnavailableReason, string> = {
  NO_NAV: 'No official NAV',
  NOT_PERMITTED: 'Not permitted by the source',
  PAYOUT_DATA_MISSING: 'No payout data for this option',
  OPTION_NOT_SUPPORTED: 'Growth options only',
  NOT_ENOUGH_HISTORY: 'NAV history too short',
  NO_NAV_NEAR_START: 'No NAV near the start',
  NO_NAV_NEAR_END: 'No NAV near the end date',
};
