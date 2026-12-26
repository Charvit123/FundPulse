/** Types and checks for the admin endpoints in docs/API_DOCUMENTATION.md. */
import {
  count,
  list,
  object,
  oneOf,
  optionalDay,
  optionalText,
  parseTotal,
  text,
} from '@/lib/parse';

const ROLES = ['VIEWER', 'OPERATOR'] as const;
export const RUN_STATUSES = ['RUNNING', 'SUCCEEDED', 'PARTIAL', 'FAILED'] as const;
export const REJECTED_KINDS = ['STOCK_PRICES', 'OFFICIAL_NAV', 'PORTFOLIO_DISCLOSURE'] as const;
export const RIGHTS = ['STORE', 'DISPLAY', 'DERIVE', 'REDISTRIBUTE', 'COMMERCIAL'] as const;
const DAY_INPUTS = ['tradeDate', 'from', 'to'] as const;
const SETTING_STATES = ['SET', 'NOT_SET', 'MISSING', 'PLACEHOLDER', 'FILE_NOT_READABLE'] as const;

export type Role = (typeof ROLES)[number];
export type RunStatus = (typeof RUN_STATUSES)[number];
export type RejectedKind = (typeof REJECTED_KINDS)[number];
export type UsageRight = (typeof RIGHTS)[number];
export type DayInput = (typeof DAY_INPUTS)[number];
export type SettingState = (typeof SETTING_STATES)[number];

export interface Account {
  username: string;
  role: Role;
  /** At the latest. It ends earlier without activity. */
  sessionEndsAt: Date;
}

export interface Pause {
  reason: string;
  since: Date;
}

export interface JobRun {
  id: number;
  job: string;
  provider: string | null;
  startedBy: string;
  status: RunStatus;
  startedAt: Date;
  finishedAt: Date | null;
  accepted: number;
  rejected: number;
  message: string | null;
}

export interface Job {
  job: string;
  /** False when it starts with the upload of a file. */
  startsByButton: boolean;
  /** Days that can be given for a run by hand. */
  inputs: readonly DayInput[];
  scheduled: boolean;
  nextAt: Date | null;
  lastTriedAt: Date | null;
  canPause: boolean;
  pause: Pause | null;
  lastRun: JobRun | null;
  lastSuccessAt: Date | null;
}

export interface Page<T> {
  rows: readonly T[];
  total: number;
}

/** What a started job answered. */
export interface RunAnswer {
  result: string;
  message: string | null;
}

export interface Feed {
  provider: string | null;
  rightsEndOn: string | null;
  pause: Pause | null;
}

export interface Overview {
  checkedAt: Date;
  demo: boolean;
  problems: readonly { area: string; code: string }[];
  prices: Feed & {
    holidaysKnownUntil: string | null;
    /** Null while prices are switched off. */
    state: {
      status: string;
      pricesAsOf: Date | null;
      receivedAt: Date | null;
      latestDailyDate: string | null;
      listed: number;
      withoutIsin: number;
      neverPriced: number;
      stale: number;
    } | null;
  };
  navs: Feed & {
    expectedDate: string | null;
    latestDate: string | null;
    lastReceivedAt: Date | null;
    plans: number;
    upToDate: number;
    behind: number;
    withoutNav: number;
  };
  portfolios: {
    sources: number;
    latestAsOf: string | null;
    lastReceivedAt: Date | null;
    schemes: number;
    current: number;
    overdue: number;
    withoutAny: number;
  };
  estimates: {
    method: string;
    released: boolean;
    approvedCategories: number;
    valuationAt: Date | null;
    shown: number;
    withheld: readonly { reason: string; count: number }[];
    /** Fractions. */
    lowestCoverage: number | null;
    medianCoverage: number | null;
  };
}

export interface JobSummary {
  job: string;
  runs: number;
  partial: number;
  failed: number;
  averageMillis: number | null;
}

export interface Metrics {
  startedAt: Date;
  memoryUsedBytes: number;
  memoryMaxBytes: number;
  databaseConnections: number | null;
  databaseConnectionsMax: number | null;
  databaseBytes: number;
  requests: {
    total: number;
    clientErrors: number;
    serverErrors: number;
    averageMillis: number | null;
    slowestMillis: number | null;
  };
  jobs: readonly JobSummary[];
}

export interface RejectedEntry {
  provider: string;
  key: string;
  reason: string;
  effect: string | null;
  sourceText: string | null;
  dataDate: string | null;
  firstSeenAt: Date;
  lastSeenAt: Date;
  fileId: number | null;
  fileName: string | null;
}

export interface ProviderSetting {
  variable: string;
  secret: boolean;
  state: SettingState;
}

export interface Provider {
  code: string;
  name: string;
  demo: boolean;
  inUse: boolean;
  delayMinutes: number | null;
  rights: readonly UsageRight[];
  rightsEndOn: string | null;
  evidenceUrl: string | null;
  reviewer: string | null;
  reviewedOn: string | null;
  settings: readonly ProviderSetting[];
}

export interface AuditEntry {
  id: number;
  at: Date;
  actor: string;
  action: string;
  target: string | null;
  outcome: string;
  details: unknown;
  requestId: string | null;
}

function flag(value: unknown): boolean {
  if (typeof value !== 'boolean') throw new Error('Expected true or false');
  return value;
}

function moment(value: unknown): Date {
  const date = new Date(text(value));
  if (Number.isNaN(date.getTime())) throw new Error('Expected a time');
  return date;
}

function required<T>(value: T | null): T {
  if (value === null) throw new Error('A value is missing');
  return value;
}

const optional = <T>(parse: (value: unknown) => T, value: unknown): T | null =>
  value === null || value === undefined ? null : parse(value);

const optionalMoment = (value: unknown) => optional(moment, value);
const optionalCount = (value: unknown) => optional(count, value);

/** A fraction, which the server may send as text or as a number. */
function fraction(value: unknown): number {
  const number = Number(value);
  if (Number.isNaN(number)) throw new Error('Expected a fraction');
  return number;
}

function pause(value: unknown): Pause {
  const { reason, since } = object(value);
  return { reason: text(reason), since: moment(since) };
}

export function parseSession(body: unknown): Account | null {
  return optional((value) => {
    const { username, role, sessionEndsAt } = object(value);
    return {
      username: text(username),
      role: required(oneOf(ROLES, role)),
      sessionEndsAt: moment(sessionEndsAt),
    };
  }, object(body).account);
}

function run(value: unknown): JobRun {
  const body = object(value);
  return {
    id: count(body.id),
    job: text(body.job),
    provider: optionalText(body.provider),
    startedBy: text(body.startedBy),
    status: required(oneOf(RUN_STATUSES, body.status)),
    startedAt: moment(body.startedAt),
    finishedAt: optionalMoment(body.finishedAt),
    accepted: count(body.accepted),
    rejected: count(body.rejected),
    message: optionalText(body.message),
  };
}

export function parseJobs(body: unknown): Job[] {
  return list(object(body).data).map((value) => {
    const job = object(value);
    return {
      job: text(job.job),
      startsByButton: job.start === 'BUTTON',
      inputs: DAY_INPUTS.filter((name) => list(job.inputs).includes(name)),
      scheduled: flag(job.scheduled),
      nextAt: optionalMoment(job.nextAt),
      lastTriedAt: optionalMoment(job.lastTriedAt),
      canPause: flag(job.canPause),
      pause: optional(pause, job.pause),
      lastRun: optional(run, job.lastRun),
      lastSuccessAt: optionalMoment(job.lastSuccessAt),
    };
  });
}

const parsePage =
  <T>(row: (value: unknown) => T) =>
  (body: unknown): Page<T> => {
    const { data, page } = object(body);
    return { rows: list(data).map(row), total: parseTotal(page) };
  };

export const parseRuns = parsePage(run);

export function parseRunAnswer(body: unknown): RunAnswer {
  const { result, message } = object(body);
  return { result: text(result), message: optionalText(message) };
}

const feed = (body: Record<string, unknown>): Feed => ({
  provider: optionalText(body.provider),
  rightsEndOn: optionalDay(body.rightsEndOn),
  pause: optional(pause, body.pause),
});

export function parseOverview(body: unknown): Overview {
  const answer = object(body);
  const prices = object(answer.prices);
  const navs = object(answer.navs);
  const nav = object(navs.navs);
  const portfolios = object(answer.portfolios);
  const estimates = object(answer.estimates);
  return {
    checkedAt: moment(answer.checkedAt),
    demo: flag(answer.demo),
    problems: list(answer.problems).map((value) => {
      const { area, code } = object(value);
      return { area: text(area), code: text(code) };
    }),
    prices: {
      ...feed(prices),
      holidaysKnownUntil: optionalDay(prices.holidaysKnownUntil),
      state: optional((value) => {
        const state = object(value);
        return {
          status: text(state.status),
          pricesAsOf: optionalMoment(state.pricesAsOf),
          receivedAt: optionalMoment(state.receivedAt),
          latestDailyDate: optionalDay(state.latestDailyDate),
          listed: count(state.listed),
          withoutIsin: count(state.withoutIsin),
          neverPriced: count(state.neverPriced),
          stale: count(state.stale),
        };
      }, prices.prices),
    },
    navs: {
      ...feed(navs),
      expectedDate: optionalDay(nav.expectedDate),
      latestDate: optionalDay(nav.latestDate),
      lastReceivedAt: optionalMoment(nav.lastReceivedAt),
      plans: count(nav.plans),
      upToDate: count(nav.upToDate),
      behind: count(nav.behind),
      withoutNav: count(nav.withoutNav),
    },
    portfolios: {
      sources: count(portfolios.sources),
      latestAsOf: optionalDay(portfolios.latestAsOf),
      lastReceivedAt: optionalMoment(portfolios.lastReceivedAt),
      schemes: count(portfolios.schemes),
      current: count(portfolios.current),
      overdue: count(portfolios.overdue),
      withoutAny: count(portfolios.withoutAny),
    },
    estimates: {
      method: text(estimates.method),
      released: flag(estimates.released),
      approvedCategories: count(estimates.approvedCategories),
      valuationAt: optionalMoment(estimates.valuationAt),
      shown: count(estimates.shown),
      withheld: Object.entries(object(estimates.withheld)).map(([reason, funds]) => ({
        reason,
        count: count(funds),
      })),
      lowestCoverage: optional(fraction, estimates.lowestCoverage),
      medianCoverage: optional(fraction, estimates.medianCoverage),
    },
  };
}

export function parseMetrics(body: unknown): Metrics {
  const metrics = object(body);
  const requests = object(metrics.requests);
  return {
    startedAt: moment(metrics.startedAt),
    memoryUsedBytes: count(metrics.memoryUsedBytes),
    memoryMaxBytes: count(metrics.memoryMaxBytes),
    databaseConnections: optionalCount(metrics.databaseConnections),
    databaseConnectionsMax: optionalCount(metrics.databaseConnectionsMax),
    databaseBytes: count(metrics.databaseBytes),
    requests: {
      total: count(requests.total),
      clientErrors: count(requests.clientErrors),
      serverErrors: count(requests.serverErrors),
      averageMillis: optionalCount(requests.averageMillis),
      slowestMillis: optionalCount(requests.slowestMillis),
    },
    jobs: list(metrics.jobs).map((value) => {
      const job = object(value);
      return {
        job: text(job.job),
        runs: count(job.runs),
        partial: count(job.partial),
        failed: count(job.failed),
        averageMillis: optionalCount(job.averageMillis),
      };
    }),
  };
}

export const parseRejected = parsePage((value): RejectedEntry => {
  const entry = object(value);
  return {
    provider: text(entry.provider),
    key: text(entry.key),
    reason: text(entry.reason),
    effect: optionalText(entry.effect),
    sourceText: optionalText(entry.sourceText),
    dataDate: optionalDay(entry.dataDate),
    firstSeenAt: moment(entry.firstSeenAt),
    lastSeenAt: moment(entry.lastSeenAt),
    fileId: optionalCount(entry.fileId),
    fileName: optionalText(entry.fileName),
  };
});

export function parseProviders(body: unknown): Provider[] {
  return list(object(body).data).map((value) => {
    const provider = object(value);
    return {
      code: text(provider.code),
      name: text(provider.name),
      demo: flag(provider.demo),
      inUse: flag(provider.inUse),
      delayMinutes: optionalCount(provider.delayMinutes),
      rights: list(provider.rights).map((right) => required(oneOf(RIGHTS, right))),
      rightsEndOn: optionalDay(provider.rightsEndOn),
      evidenceUrl: optionalText(provider.evidenceUrl),
      reviewer: optionalText(provider.reviewer),
      reviewedOn: optionalDay(provider.reviewedOn),
      settings: list(provider.settings).map((item) => {
        const { variable, secret, state } = object(item);
        return {
          variable: text(variable),
          secret: flag(secret),
          state: required(oneOf(SETTING_STATES, state)),
        };
      }),
    };
  });
}

export const parseAuditLog = parsePage((value): AuditEntry => {
  const entry = object(value);
  return {
    id: count(entry.id),
    at: moment(entry.at),
    actor: text(entry.actor),
    action: text(entry.action),
    target: optionalText(entry.target),
    outcome: text(entry.outcome),
    details: entry.details ?? null,
    requestId: optionalText(entry.requestId),
  };
});
