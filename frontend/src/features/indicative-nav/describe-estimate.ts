import type { DataStatus } from '@/components/Badge';
import type { EstimateTone } from '@/components/Card';
import type {
  FundEstimate,
  OnlyPercentReason,
  UnavailableReason,
  WithheldReason,
} from './estimate-data';
import type { HoldingProblem, NoContributionsReason } from './contribution-data';

export const unavailableTexts: Record<UnavailableReason, { short: string; long: string }> = {
  CATEGORY_NOT_SUPPORTED: {
    short: 'Category not supported',
    long: 'No indicative estimate for this category. Estimates exist only for domestic equity categories that have been approved for the method.',
  },
  NOT_CALCULATED: {
    short: 'Not calculated yet',
    long: 'No estimate has been calculated yet. Estimates are made during market hours on trading days.',
  },
  NOT_PERMITTED: {
    short: 'Not permitted',
    long: 'FundPulse does not have permission to show an estimate from this data.',
  },
  NOT_RELEASED: {
    short: 'Accuracy not checked yet',
    long: 'Estimates for this fund are hidden until their accuracy has been checked against official NAVs.',
  },
};

export const withheldTexts: Record<WithheldReason, { short: string; long: string }> = {
  NOT_OPEN_ENDED: {
    short: 'Not an open-ended fund',
    long: 'The method covers only funds that are known to be open-ended.',
  },
  FUND_ENDED: { short: 'Fund has ended', long: 'This fund has closed or merged into another.' },
  NO_PORTFOLIO: {
    short: 'No portfolio',
    long: 'No disclosed portfolio is available for this fund.',
  },
  PORTFOLIO_TOO_OLD: {
    short: 'Portfolio too old',
    long: 'The latest disclosed portfolio is more than 45 days old.',
  },
  TOO_LITTLE_EQUITY: {
    short: 'Too little Indian equity',
    long: 'Less than 85% of the portfolio is in Indian shares.',
  },
  TOO_MUCH_FOREIGN_EQUITY: {
    short: 'Too many foreign shares',
    long: 'More than 5% of the portfolio is in foreign shares, which the method does not cover.',
  },
  TOO_MANY_DERIVATIVES: {
    short: 'Too many derivatives',
    long: 'More than 5% of the portfolio is in derivatives, which the method does not cover.',
  },
  TOO_MUCH_UNCLASSIFIED: {
    short: 'Portfolio not fully classified',
    long: 'The type of asset is unknown for more than 5% of the portfolio.',
  },
  CORPORATE_ACTIONS_UNKNOWN: {
    short: 'Splits and dividends unknown',
    long: 'No source has confirmed whether these companies had splits, bonus issues or dividends. Without that, a price change can be misleading.',
  },
  LOW_COVERAGE: {
    short: 'Too few usable prices',
    long: 'Less than 85% of the fund’s shares, by weight, have a usable price.',
  },
};

export const onlyPercentTexts: Record<OnlyPercentReason, string> = {
  NO_NAV_OF_PREVIOUS_DAY:
    'The official NAV of the previous trading day is not available, so there is no value in rupees.',
  NAV_NOT_PERMITTED:
    'FundPulse does not have permission to calculate from the official NAV, so there is no value in rupees.',
  PAYOUT_DATA_MISSING:
    'IDCW options can pay out on any day, which lowers their NAV. Payout data is not available, so there is no value in rupees.',
  OPTION_NOT_SUPPORTED:
    'Values in rupees are calculated for Growth options only, so there is only a percentage.',
};

export const problemTexts: Record<HoldingProblem, string> = {
  NO_WEIGHT: 'No weight disclosed',
  NO_ISIN: 'No valid ISIN disclosed',
  NOT_LISTED: 'Not found in the price source',
  AMBIGUOUS_ISIN: 'Several stocks have this ISIN',
  CORPORATE_ACTION: 'Split, bonus issue, dividend or similar event',
  NO_PRICE: 'No price received',
  STALE_PRICE: 'Price too old, or trading suspended',
  NO_PREVIOUS_CLOSE: 'No previous close',
  NO_DISCLOSURE_CLOSE: 'No close for the portfolio date',
  LARGE_MOVE: 'Moved over 20%, so the price needs checking',
};

export const noContributionsTexts: Record<NoContributionsReason, string> = {
  ESTIMATE_UNAVAILABLE: 'There is no estimate to split into shares.',
  ESTIMATE_WITHHELD:
    'The estimate is withheld, so its parts are not shown either. They would add up to a figure that is not reliable enough.',
  NOT_RECONCILED:
    'The parts do not add up to the estimate, which points to an error in the data. They stay hidden until a new estimate is correct.',
};

/** The one status that matters most to a reader. Null for the final estimate of a session, which has its own words. */
export function statusOf(estimate: FundEstimate): DataStatus | null {
  if (estimate.status === 'UNAVAILABLE' || estimate.status === 'WITHHELD') return estimate.status;
  if (estimate.basis.freshness === 'STALE') return 'STALE';
  if (estimate.status === 'PARTIAL') return 'PARTIAL';
  return estimate.basis.sessionEnded ? null : estimate.basis.freshness;
}

export function toneOf(estimate: FundEstimate): EstimateTone {
  if (estimate.status === 'UNAVAILABLE' || estimate.status === 'WITHHELD') return 'withheld';
  return estimate.basis.freshness === 'STALE' ? 'stale' : 'current';
}
