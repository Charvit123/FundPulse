import { withheldTexts } from '@/features/indicative-nav/describe-estimate';
import { formatWeight } from '@/lib/format';
import type {
  AccuracyGroupName,
  AccuracyPeriod,
  AccuracySummary,
  DayResult,
  EstimateBasis,
  ExclusionReason,
  NoAccuracyReason,
} from './accuracy-data';

export const accuracyPeriodChoices: readonly { value: AccuracyPeriod; label: string }[] = [
  { value: '1M', label: '1 month' },
  { value: '3M', label: '3 months' },
  { value: '6M', label: '6 months' },
  { value: '1Y', label: '1 year' },
];

export const basisChoices: readonly { value: EstimateBasis; label: string }[] = [
  { value: 'LAST_INTRADAY', label: 'Last estimate of the day' },
  { value: 'OFFICIAL_CLOSE', label: 'With official closing prices' },
];

export const basisTexts: Record<EstimateBasis, string> = {
  LAST_INTRADAY:
    'The very last estimate of each session, as readers saw it. An earlier estimate never takes its place, even if it was closer.',
  OFFICIAL_CLOSE:
    'The same method repeated with the official closing prices of the day. Readers never saw these estimates. They show how much of the error comes from the method and the old portfolio, and not from the time of the prices.',
};

export const noAccuracyTexts: Record<NoAccuracyReason, { title: string; text: string }> = {
  CATEGORY_NOT_SUPPORTED: {
    title: 'No estimates for this category',
    text: 'Estimates exist only for domestic equity categories that have been approved for the method, so there is nothing to compare.',
  },
  PAYOUT_DATA_MISSING: {
    title: 'IDCW options are not compared',
    text: 'They can pay out on any day, which lowers their NAV. Without payout data that would look like an error of the estimate. Choose the Growth option of the fund.',
  },
  OPTION_NOT_SUPPORTED: {
    title: 'This option is not compared',
    text: 'Only Growth options are compared, because other options can change their NAV for reasons that the estimate does not cover.',
  },
  NO_RESULTS: {
    title: 'Nothing has been compared yet',
    text: 'A day appears here once the official NAV of that day has been published. FundPulse only compares estimates that it stored on the day itself. It does not make them up afterwards.',
  },
  NOT_PERMITTED: {
    title: 'Not permitted',
    text: 'FundPulse does not have permission to show figures worked out from this data.',
  },
  NOT_RELEASED: {
    title: 'The accuracy is still being checked',
    text: 'Estimates from real data and their results stay hidden until enough days have been compared and reviewed.',
  },
};

export const exclusionTexts: Record<ExclusionReason, { short: string; long: string }> = {
  NO_ESTIMATE: { short: 'No estimate', long: 'No estimate was stored for the day.' },
  ESTIMATE_NOT_NEAR_CLOSE: {
    short: 'Estimate ended too early',
    long: 'The last estimate used prices from more than 15 minutes before the end of trading.',
  },
  ESTIMATE_WITHHELD: {
    short: 'Estimate withheld',
    long: 'The last estimate was withheld, so there was no figure to compare.',
  },
  SOURCE_NOT_PERMITTED: {
    short: 'Not permitted',
    long: 'There is no permission to calculate from the official NAV or the prices.',
  },
  NO_BASE_NAV: {
    short: 'No starting NAV',
    long: 'The official NAV of the previous trading day is missing, and the estimate starts from it.',
  },
  NO_OFFICIAL_NAV: {
    short: 'No official NAV',
    long: 'The official NAV of the day had not arrived by 11:00 IST on the next day. The day is compared if it arrives later.',
  },
  LARGE_NAV_CHANGE: {
    short: 'NAV changed by over 20%',
    long: 'The official NAV differs by more than 20% from the previous one, which points to a data error or a change in the value of a unit.',
  },
};

export const groupTexts: Record<AccuracyGroupName, string> = {
  COVERAGE_COMPLETE: 'All shares had a usable price',
  COVERAGE_PARTIAL: 'Some shares had no usable price',
  PORTFOLIO_UP_TO_15_DAYS: 'Portfolio up to 15 days old',
  PORTFOLIO_16_TO_30_DAYS: 'Portfolio 16 to 30 days old',
  PORTFOLIO_OVER_30_DAYS: 'Portfolio over 30 days old',
};

/** "1 day", "2 days" */
export const plural = (number: number, one: string, many = `${one}s`): string =>
  `${number.toLocaleString('en-IN')} ${number === 1 ? one : many}`;

/** The size of an error as text without its sign. */
export const withoutSign = (value: string): string => value.replace(/^-/, '');

/** Says how close the estimates were only when there are enough days. */
export function headlineOf({ comparisons, statistics }: AccuracySummary, ofOneFund: boolean) {
  if (statistics) {
    const within = `the estimate was within ${formatWeight(statistics.error.median)}`;
    return ofOneFund ? `On half of the days, ${within}` : `In half of all comparisons, ${within}`;
  }
  return comparisons > 0 ? 'Not enough days yet' : undefined;
}

/** True when a forecast that nothing changes was at least as close as the estimates. */
export const noChangeWins = ({ statistics }: AccuracySummary): boolean =>
  statistics !== null && Number(statistics.noChange.median) <= Number(statistics.error.median);

export function whyLeftOut({ exclusion, withheld }: DayResult): string | null {
  if (!exclusion) return null;
  const { short } = exclusionTexts[exclusion];
  return withheld ? `${short}: ${withheldTexts[withheld].short.toLowerCase()}` : short;
}
