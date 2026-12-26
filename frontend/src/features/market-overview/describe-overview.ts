import {
  formatDay,
  formatIstDate,
  formatIstMoment,
  formatIstTime,
  formatPercent,
} from '@/lib/format';
import { withheldTexts } from '@/features/indicative-nav/describe-estimate';
import type {
  Direction,
  MarketBasis,
  MarketEstimates,
  MarketOverview,
  MarketSession,
  NoEstimates,
  OverviewNotice,
  SessionState,
} from './overview-data';

const DAY_MS = 86_400_000;

export const noEstimatesTexts: Record<NoEstimates, string> = {
  NO_SUPPORTED_FUNDS:
    'No fund of a category that the method covers is known yet. Estimates need a permitted list of schemes, their disclosed portfolios and stock prices.',
  NOT_CALCULATED:
    'No estimate has been calculated yet. Estimates are made during market hours on trading days.',
  NOT_PERMITTED: 'FundPulse does not have permission to show estimates from this data.',
  NOT_RELEASED: 'Estimates are hidden until their accuracy has been checked against official NAVs.',
};

export const noCategoriesTexts = {
  NO_NAV: 'No official NAV has been received that FundPulse may show.',
  NOT_PERMITTED: 'The source of these NAVs has not given permission for calculations with them.',
} as const;

export const NO_INDICES =
  'Index levels such as those of Nifty or Sensex need a licence from their provider. FundPulse has none yet, so it shows no levels.';

export const sessionTexts: Record<SessionState, string> = {
  BEFORE_OPEN: 'Not open yet',
  OPEN: 'Market open',
  CLOSING_AUCTION: 'Closing auction',
  CLOSED: 'Closed for the day',
  HOLIDAY: 'Market holiday',
  WEEKEND: 'Closed for the weekend',
  UNKNOWN: 'Hours not known',
};

const words: Record<Direction, { now: string; past: string }> = {
  MOSTLY_UP: { now: 'up', past: 'Most equity funds were estimated to be up' },
  MOSTLY_DOWN: { now: 'down', past: 'Most equity funds were estimated to be down' },
  MOSTLY_UNCHANGED: { now: 'unchanged', past: 'Most equity funds were estimated to be unchanged' },
  MIXED: { now: '', past: 'Estimates for equity funds were mixed' },
};

/** Says what the estimates show. It never says why, and never what to do. */
export function headline(
  { basis, direction }: Pick<MarketEstimates, 'basis' | 'direction'>,
  today: string,
): string {
  if (!direction) return 'No equity fund has a reliable estimate at this time';
  const { now, past } = words[direction];
  if (basis.tradeDate !== today) return `${past} on ${formatDay(basis.tradeDate)}`;
  // Old prices say nothing about this moment.
  if (basis.freshness === 'STALE') return `${past} at ${formatIstTime(basis.valuationAt)}`;
  if (basis.sessionEnded) return `${past} at today’s close`;
  return direction === 'MIXED'
    ? 'Estimates for equity funds are mixed today'
    : `Most equity funds are estimated to be ${now} today`;
}

const funds = (count: number) => (count === 1 ? '1 fund' : `${count} funds`);
const have = (count: number) => (count === 1 ? 'has' : 'have');

/** For example "2 funds have no estimate: too few usable prices (1), portfolio too old (1)." */
export function describeMissing({
  funds: { withoutEstimate },
  missing,
}: Pick<MarketEstimates, 'funds' | 'missing'>): string | null {
  if (withoutEstimate === 0) return null;
  const known = missing.flatMap(({ reason, funds: number }) => {
    const text = (withheldTexts as Partial<Record<string, { short: string }>>)[reason];
    return text ? `${lowerFirst(text.short)} (${number})` : [];
  });
  const reasons = known.length > 0 ? `: ${known.join(', ')}` : '';
  return `${funds(withoutEstimate)} ${have(withoutEstimate)} no estimate${reasons}.`;
}

/** Keeps abbreviations such as "NAV". */
const lowerFirst = (text: string) =>
  /^[A-Z][a-z]/.test(text) ? text[0]!.toLowerCase() + text.slice(1) : text;

export function describeNotice({ kind, funds: number }: OverviewNotice): string {
  const count = number ?? 0;
  switch (kind) {
    case 'PRICES_UNAVAILABLE':
      return 'Stock prices are not available, so nothing here shows the market of this moment.';
    case 'PRICES_STALE':
      return 'Stock prices are older than they should be.';
    case 'ESTIMATES_STALE':
      return 'The estimates were made from old prices. The market may have moved since.';
    case 'ESTIMATES_NOT_RELEASED':
      return noEstimatesTexts.NOT_RELEASED;
    case 'FUNDS_WITHOUT_ESTIMATE':
      return `${funds(count)} ${have(count)} no estimate and ${count === 1 ? 'is' : 'are'} not counted as up or down.`;
    case 'NAVS_LATE':
      return `The latest official NAV of ${funds(count)} is older than expected.`;
    case 'PORTFOLIOS_OVERDUE':
      return `A newer portfolio of ${funds(count)} should have been disclosed by now.`;
    case 'HOLIDAYS_UNKNOWN':
      return 'The market holidays of this year are not entered yet, so session times may be wrong.';
  }
}

/** Notices for which the figures on the page can mislead. The others are for information. */
export const isSerious = ({ kind }: OverviewNotice): boolean =>
  kind === 'PRICES_UNAVAILABLE' ||
  kind === 'PRICES_STALE' ||
  kind === 'ESTIMATES_STALE' ||
  kind === 'HOLIDAYS_UNKNOWN';

/** Session times in one line, for example "09:15 to 15:30 IST, closing auction to 15:40 IST". */
export function describeHours({ hours, state, holiday }: MarketSession): string {
  if (!hours) {
    return state === 'HOLIDAY' ? (holiday ?? 'No trading today') : 'No trading today';
  }
  const from = formatIstTime(hours.opensAt).replace(' IST', '');
  const auction =
    hours.endsAt > hours.closesAt ? `, closing auction to ${formatIstTime(hours.endsAt)}` : '';
  return `${from} to ${formatIstTime(hours.closesAt)}${auction}`;
}

export interface DataAge {
  label: string;
  /** Large, because the age is part of the message. */
  age: string;
  detail: string;
  /** Older than it should be. */
  late: boolean;
}

/** How old each kind of data is. */
export function dataAges({
  createdAt,
  session,
  freshness,
  indices,
}: Pick<MarketOverview, 'createdAt' | 'session' | 'freshness' | 'indices'>): DataAge[] {
  const { prices, officialNavs, portfolios } = freshness;
  const daysOld = (day: string) => describeDays(session.date, day);
  const index = indices.list
    .map(({ date }) => date)
    .sort()
    .at(-1);
  return [
    {
      label: 'Stock prices',
      ...(prices.pricesAsOf && prices.status !== 'UNAVAILABLE'
        ? {
            age: describeAge(prices.pricesAsOf, createdAt),
            detail: formatIstMoment(prices.pricesAsOf, createdAt),
          }
        : { age: 'Not available', detail: 'No source of prices is active' }),
      late: prices.status === 'STALE',
    },
    {
      label: 'Official NAV',
      ...(officialNavs.newest
        ? {
            age: daysOld(officialNavs.newest),
            detail:
              formatDay(officialNavs.newest) +
              (officialNavs.late > 0 ? `, older for ${funds(officialNavs.late)}` : ''),
          }
        : { age: 'Not available', detail: 'No NAV received' }),
      // A few late funds are named above. The badge is for when all of them are behind.
      late:
        officialNavs.newest !== null &&
        officialNavs.expected !== null &&
        officialNavs.newest < officialNavs.expected,
    },
    {
      label: 'Fund portfolios',
      ...(portfolios.newest
        ? {
            age: daysOld(portfolios.newest),
            detail:
              portfolios.oldest && portfolios.oldest !== portfolios.newest
                ? `${formatDay(portfolios.newest)}, oldest ${formatDay(portfolios.oldest)}`
                : formatDay(portfolios.newest),
          }
        : { age: 'Not available', detail: 'No portfolio received' }),
      late: portfolios.disclosed > 0 && portfolios.overdue === portfolios.disclosed,
    },
    {
      label: 'Market indices',
      ...(index
        ? { age: daysOld(index), detail: formatDay(index) }
        : { age: 'Not licensed', detail: 'No levels are shown' }),
      late: false,
    },
  ];
}

function describeDays(today: string, day: string): string {
  const days = Math.round((Date.parse(today) - Date.parse(day)) / DAY_MS);
  return days <= 0 ? 'From today' : days === 1 ? '1 day old' : `${days} days old`;
}

function describeAge(instant: Date, now: Date): string {
  const minutes = Math.max(0, Math.floor((now.getTime() - instant.getTime()) / 60_000));
  if (minutes < 60) return `${minutes} min old`;
  if (formatIstDate(instant) === formatIstDate(now)) {
    const hours = Math.floor(minutes / 60);
    return hours === 1 ? '1 hour old' : `${hours} hours old`;
  }
  const istDay = (time: Date) =>
    new Date(time.getTime() + 5.5 * 3_600_000).toISOString().slice(0, 10);
  return describeDays(istDay(now), istDay(instant));
}

/** The time that estimates are for, such as "14:20 IST, 24 Dec 2026". Every panel with estimates shows it. */
export const estimatedAt = ({ valuationAt }: Pick<MarketBasis, 'valuationAt'>): string =>
  `${formatIstTime(valuationAt)}, ${formatIstDate(valuationAt)}`;

/** For labels of the median, for example "+0.27% est.". */
export const formatEstimate = (percent: string): string => `${formatPercent(percent)} est.`;
