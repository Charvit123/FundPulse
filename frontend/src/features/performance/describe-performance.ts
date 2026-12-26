import { formatDay } from '@/lib/format';
import type {
  ComparisonWarning,
  PeriodReturn,
  ReturnPeriod,
  UnavailableReason,
} from './performance-data';

export const periodLabels: Record<ReturnPeriod, string> = {
  '1D': 'Latest day',
  '1W': '1 week',
  '1M': '1 month',
  '3M': '3 months',
  '6M': '6 months',
  '1Y': '1 year',
  '3Y': '3 years',
  '5Y': '5 years',
  '10Y': '10 years',
  SINCE_FIRST_NAV: 'Since the first NAV here',
};

/** Why one period has no return. */
export function describeMissing(
  { unavailable }: Pick<PeriodReturn, 'unavailable'>,
  firstNavDate: string | null,
): string {
  switch (unavailable) {
    case 'NOT_ENOUGH_HISTORY':
      return firstNavDate ? `NAVs start on ${formatDay(firstNavDate)}` : 'Not enough history';
    case 'NO_NAV_NEAR_START':
      return 'No NAV near the start';
    case 'NO_NAV_NEAR_END':
      return 'No NAV near the end date';
    default:
      return 'Not available';
  }
}

/** Why a plan has no returns at all. */
export function describeUnavailable(reason: UnavailableReason): {
  title: string;
  description: string;
} {
  switch (reason) {
    case 'PAYOUT_DATA_MISSING':
      return {
        title: 'Returns are not shown for this option',
        description:
          'An IDCW option pays part of its value out to investors, which lowers its NAV. Payout data is not available, so a return from the NAV alone would be too low.',
      };
    case 'OPTION_NOT_SUPPORTED':
      return {
        title: 'Returns are not shown for this option',
        description:
          'Returns are calculated for Growth options only. This plan has a bonus option, or its source does not say which option it is.',
      };
    case 'NOT_PERMITTED':
      return {
        title: 'Returns cannot be shown',
        description:
          'The source of these NAVs has not given permission for calculations with them.',
      };
    case 'NOT_ENOUGH_HISTORY':
      return {
        title: 'There is not enough NAV history yet',
        description: 'A return needs NAVs at both the start and the end of the period.',
      };
    case 'NO_NAV_NEAR_START':
      return {
        title: 'Too many NAVs are missing',
        description: 'No NAV was received near the start of any of these periods.',
      };
    default:
      return {
        title: 'No official NAV is available',
        description:
          'FundPulse has not received a NAV for this plan, or does not have permission to show it.',
      };
  }
}

export const warningTexts: Record<ComparisonWarning, string> = {
  DIFFERENT_CATEGORIES:
    'The funds are from different categories, which hold different things and carry different risks.',
  DIFFERENT_PLANS: 'Direct and Regular plans are mixed. They have different costs.',
  DIFFERENT_DATES:
    'For at least one period, not all funds have a NAV on the same days. Each figure shows its start date.',
};

export const PAST_PERFORMANCE =
  'Past performance may or may not be sustained in the future. It is not a promise or a recommendation.';

export const LARGE_CHANGE =
  'Includes a NAV more than 20% away from the one before it. That can be a market fall, missing days or a change in the value of a unit, so check it before relying on this figure.';
