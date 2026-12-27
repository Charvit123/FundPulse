import { ApiError } from '@/lib/api-client';
import { describeError } from '@/lib/describe-error';
import type {
  DayInput,
  RejectedKind,
  RunAnswer,
  RunStatus,
  SettingState,
  UsageRight,
} from './admin-data';

type Words = Readonly<Partial<Record<string, string>>>;

/** For example "LOW_COVERAGE" as "Low coverage", for codes that a newer server may add. */
function readable(code: string): string {
  const words = code.toLowerCase().replaceAll('_', ' ');
  return words.charAt(0).toUpperCase() + words.slice(1);
}

const jobs: Words = {
  STOCK_PRICES: 'Stock prices during the day',
  DAILY_STOCK_PRICES: 'End-of-day stock prices',
  OFFICIAL_NAV: 'Official NAVs',
  FUND_DATA: 'Fund list, NAVs and portfolios',
  INDICATIVE_NAV: 'Indicative NAV estimates',
  CLOSING_ESTIMATE: 'Estimates from closing prices',
  RECONCILIATION: 'Estimates against official NAVs',
  STOCK_ISINS: 'Stock ISIN list',
  PORTFOLIO_DISCLOSURE: 'Portfolio files',
};
export const jobName = (job: string) => jobs[job] ?? readable(job);

const areas: Words = {
  ...jobs,
  PORTFOLIOS: 'Portfolios',
  ESTIMATES: 'Estimates',
  STOCK_PRICES: 'Stock prices',
};
export const areaName = (area: string) => areas[area] ?? readable(area);

/** What is wrong, and what an operator can do. docs/OPERATIONS.md has the full steps. */
const problems: Words = {
  NO_PROVIDER: 'No data source is configured, so nothing is fetched.',
  STORE_RIGHT_NOT_CONFIRMED:
    'The right to store this data is not recorded, so nothing is fetched. Record it under Data sources once you have the permission.',
  DISPLAY_RIGHT_NOT_CONFIRMED:
    'The right to display this data is not recorded, so visitors do not see it.',
  RIGHTS_END_SOON: 'The rights to this data end within 30 days. Renew them or plan the switch-off.',
  PAUSED: 'The schedule is paused by an operator.',
  REPEATED_FAILURES: 'At least three runs in a row failed. Read the messages under Jobs.',
  PRICES_STALE: 'The newest prices are older than they should be.',
  NO_PRICES: 'No prices have been received yet.',
  DAILY_PRICES_MISSING: 'The previous trading day has no end-of-day prices. Run that job again.',
  STOCKS_WITHOUT_ISIN:
    'Some stocks have no ISIN, so they cannot be matched with holdings. Upload a newer ISIN list.',
  HOLIDAYS_MISSING: 'The trading holidays of the coming weeks are not recorded.',
  NAVS_LATE: 'No plan has the NAV that should have arrived by now.',
  SOME_NAVS_MISSING: 'Some plans do not have the NAV that should have arrived by now.',
  NO_SOURCES: 'No fund house is set up for portfolio files.',
  PORTFOLIOS_OVERDUE: 'Some funds have only an old portfolio. Upload the newer files.',
  ESTIMATES_LATE: 'The market is open, but there is no recent estimate.',
  SOME_ESTIMATES_WITHHELD: 'Some funds have no estimate. The reasons are listed below.',
  SCHEDULE_CRASHED: 'The scheduled work ended with an unexpected error. Look in the server log.',
  LAST_RUN_FAILED: 'The last run failed. Its message is under Jobs.',
};
export const problemText = (code: string) => problems[code] ?? readable(code);

export const statusName: Record<RunStatus, string> = {
  RUNNING: 'Running',
  SUCCEEDED: 'Succeeded',
  PARTIAL: 'Partly',
  FAILED: 'Failed',
};

const results: Words = {
  SUCCEEDED: 'The run succeeded.',
  PARTIAL: 'The run ended, but some data could not be used.',
  FAILED: 'The run failed.',
  RUNNING: 'The run has started and goes on in the background.',
  BUSY: 'Nothing was started.',
  ALREADY_RUNNING: 'Nothing was started, because this job is already running.',
  MARKET_CLOSED: 'Nothing was started, because the market is closed.',
  MARKET_OPEN: 'Nothing was started, because the market is still open.',
  PAUSED: 'Nothing was started, because the schedule is paused.',
  WAITING_AFTER_FAILURES: 'Nothing was started, because the job waits after repeated failures.',
  NOT_PERMITTED: 'Nothing was started, because the right to store this data is not recorded.',
  NO_PROVIDER: 'Nothing was started, because no data source is configured.',
  NO_PRICES: 'Nothing was calculated, because there are no usable prices.',
  NOT_SUPPORTED: 'Nothing was started, because this kind of file cannot be read.',
  NOTHING_TO_DO: 'There was nothing to do.',
};
/** The message of a refusal already says all of it. After a run, it adds what went wrong. */
export function answerText({ result, message }: RunAnswer): string {
  const words = results[result] ?? `${readable(result)}.`;
  if (!message) return words;
  return ['SUCCEEDED', 'PARTIAL', 'FAILED', 'BUSY'].includes(result)
    ? `${words} ${message}`
    : message;
}
export const resultWorked = (result: string) =>
  ['SUCCEEDED', 'RUNNING', 'NOTHING_TO_DO'].includes(result);

export const dayInputName: Record<DayInput, string> = {
  tradeDate: 'Trading day',
  from: 'First day',
  to: 'Last day',
};

export const kindName: Record<RejectedKind, string> = {
  STOCK_PRICES: 'Stock prices',
  OFFICIAL_NAV: 'Official NAVs',
  PORTFOLIO_DISCLOSURE: 'Portfolio files',
};

export const rejectionText = readable;

export const rightName: Record<UsageRight, string> = {
  STORE: 'Store',
  DISPLAY: 'Display',
  DERIVE: 'Calculate from it',
  REDISTRIBUTE: 'Redistribute',
  COMMERCIAL: 'Commercial use',
};

export const settingStateName: Record<SettingState, string> = {
  SET: 'Set',
  NOT_SET: 'Not set, optional',
  MISSING: 'Missing',
  PLACEHOLDER: 'Still the example text',
  FILE_NOT_READABLE: 'File cannot be read',
};

const actions: Words = {
  SIGN_IN: 'Sign in',
  SIGN_OUT: 'Sign out',
  SAVE_ACCOUNT: 'Save account',
  DISABLE_ACCOUNT: 'Disable account',
  RUN_JOB: 'Run job',
  READ_FILE_AGAIN: 'Read file again',
  PAUSE_JOB: 'Pause schedule',
  RESUME_JOB: 'Resume schedule',
  UPLOAD_ISINS: 'Upload ISIN list',
  UPLOAD_PORTFOLIO: 'Upload portfolio file',
  RECORD_RIGHTS: 'Record rights',
};
export const actionName = (action: string) => actions[action] ?? readable(action);
export const outcomeName = readable;
export const targetName = (target: string) => jobs[target] ?? target;

const fields: Words = { ...dayInputName, evidenceUrl: 'The address', reason: 'The reason' };

/** The words of the server for a refused input, otherwise the general ones. */
export function failureText(error: unknown): string {
  if (error instanceof ApiError) {
    if (error.fieldErrors.length > 0) {
      return error.fieldErrors
        .map(({ field, message }) => `${fields[field] ?? field} ${message}.`)
        .join(' ');
    }
    if (error.status === 403) return 'Your account may not do this.';
  }
  const { title, description } = describeError(error);
  return `${title}. ${description}`;
}

const wholeNumber = new Intl.NumberFormat('en-IN');
export const formatCount = (value: number) => wholeNumber.format(value);

const megabytes = new Intl.NumberFormat('en-IN', { maximumFractionDigits: 0 });
export const formatMegabytes = (bytes: number) => `${megabytes.format(bytes / 1024 ** 2)} MB`;

export function formatDuration(millis: number): string {
  if (millis < 1000) return `${millis} ms`;
  const seconds = Math.round(millis / 1000);
  return seconds < 120 ? `${seconds} s` : `${Math.round(seconds / 60)} min`;
}
