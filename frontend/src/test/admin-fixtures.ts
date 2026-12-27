// Used by the browser tests too, so this file must not import application code.

/** Test fixtures in the shape of the admin endpoints. Every name, file and address is invented. */
export const operator = {
  account: { username: 'test-operator', role: 'OPERATOR', sessionEndsAt: '2026-12-24T14:00:00Z' },
};
export const viewer = {
  account: { username: 'test-viewer', role: 'VIEWER', sessionEndsAt: '2026-12-24T14:00:00Z' },
};
export const nobody = { account: null };

const listOf = (data: unknown[], size = 25, totalElements = data.length) => ({
  data,
  page: { number: 0, size, totalElements },
});

const run = (id: number, job: string, status: string, more: Record<string, unknown> = {}) => ({
  id,
  job,
  provider: 'DEMO_FEED',
  startedBy: 'SCHEDULE',
  status,
  startedAt: '2026-12-24T08:50:00Z',
  finishedAt: '2026-12-24T08:50:04Z',
  accepted: 1200,
  rejected: 0,
  message: null as string | null,
  ...more,
});

export const failedRun = run(41, 'OFFICIAL_NAV', 'FAILED', {
  startedBy: 'OPERATOR',
  accepted: 0,
  message: 'The source did not answer in time.',
});
export const runningRun = run(42, 'RECONCILIATION', 'RUNNING', {
  finishedAt: null,
  provider: null,
});

export const runList = () =>
  listOf([
    runningRun,
    failedRun,
    run(40, 'STOCK_PRICES', 'PARTIAL', { rejected: 3, message: '1 of 4 files was missing.' }),
    run(39, 'PORTFOLIO_DISCLOSURE', 'FAILED', { message: 'The file is not a spreadsheet.' }),
  ]);

const job = (code: string, more: Record<string, unknown> = {}) => ({
  job: code,
  start: 'BUTTON',
  inputs: [] as string[],
  scheduled: true,
  nextAt: '2026-12-24T09:30:00Z' as string | null,
  lastTriedAt: '2026-12-24T09:00:00Z',
  crashed: false,
  canPause: false,
  pause: null as { reason: string; since: string } | null,
  lastRun: null as unknown,
  lastSuccessAt: null as string | null,
  ...more,
});

export const jobList = (lastReconciliation: unknown = null) => ({
  data: [
    job('STOCK_PRICES', {
      inputs: ['tradeDate'],
      canPause: true,
      lastRun: run(40, 'STOCK_PRICES', 'PARTIAL'),
      lastSuccessAt: '2026-12-24T08:35:00Z',
    }),
    job('DAILY_STOCK_PRICES', { inputs: ['to', 'from'], canPause: true }),
    job('OFFICIAL_NAV', {
      canPause: true,
      pause: { reason: 'The source is being changed', since: '2026-12-24T07:00:00Z' },
      lastRun: failedRun,
    }),
    job('FUND_DATA'),
    job('INDICATIVE_NAV'),
    job('CLOSING_ESTIMATE'),
    job('RECONCILIATION', { inputs: ['from'], lastRun: lastReconciliation }),
    job('STOCK_ISINS', { start: 'UPLOAD', scheduled: false, nextAt: null }),
    job('PORTFOLIO_DISCLOSURE', { start: 'UPLOAD', scheduled: false, nextAt: null }),
  ],
});

export const overview = () => ({
  checkedAt: '2026-12-24T09:05:00Z',
  demo: true,
  problems: [
    { area: 'STOCK_PRICES', code: 'STOCKS_WITHOUT_ISIN' },
    { area: 'OFFICIAL_NAV', code: 'PAUSED' },
    { area: 'OFFICIAL_NAV', code: 'LAST_RUN_FAILED' },
    { area: 'ESTIMATES', code: 'SOME_NEW_PROBLEM' },
  ],
  prices: {
    problems: ['STOCKS_WITHOUT_ISIN'],
    provider: 'DEMO_FEED',
    rightsEndOn: '2027-12-31',
    pause: null,
    prices: {
      status: 'DELAYED',
      pricesAsOf: '2026-12-24T08:50:00Z',
      receivedAt: '2026-12-24T09:05:00Z',
      securitiesListedOn: '2026-12-24',
      listed: 2000,
      withoutIsin: 12,
      neverPriced: 3,
      stale: 8,
      latestDailyDate: '2026-12-23',
    } as Record<string, unknown> | null,
    holidaysKnownUntil: '2027-12-31',
  },
  navs: {
    problems: ['PAUSED'],
    provider: 'DEMO_NAVS',
    rightsEndOn: null,
    pause: { reason: 'The source is being changed', since: '2026-12-24T07:00:00Z' },
    navs: {
      expectedDate: '2026-12-23',
      latestDate: '2026-12-23',
      lastReceivedAt: '2026-12-23T17:30:00Z',
      plans: 500,
      upToDate: 450,
      behind: 40,
      withoutNav: 10,
    },
  },
  portfolios: {
    sources: 1,
    latestAsOf: '2026-11-30',
    lastReceivedAt: '2026-12-10T06:00:00Z',
    schemes: 100,
    current: 80,
    overdue: 5,
    withoutAny: 15,
  },
  estimates: {
    problems: [],
    method: 'EQ-1',
    released: false,
    approvedCategories: 2,
    valuationAt: '2026-12-24T08:50:00Z',
    calculatedAt: '2026-12-24T09:05:00Z',
    shown: 18,
    withheld: { LOW_COVERAGE: 2 },
    lowestCoverage: 0.9512,
    medianCoverage: 0.9999,
  },
});

export const metrics = () => ({
  startedAt: '2026-12-24T02:00:00Z',
  memoryUsedBytes: 268435456,
  memoryMaxBytes: 1073741824,
  databaseConnections: 1,
  databaseConnectionsMax: 10,
  databaseBytes: 104857600,
  requests: {
    total: 12000,
    clientErrors: 15,
    serverErrors: 0,
    averageMillis: 22,
    slowestMillis: 1500,
  },
  jobs: [{ job: 'STOCK_PRICES', runs: 96, partial: 1, failed: 0, averageMillis: 4200 }],
});

export const rejectedData = (kind: string) =>
  listOf([
    kind === 'PORTFOLIO_DISCLOSURE'
      ? {
          provider: 'DEMO_HOUSE',
          key: 'Sheet A, row 12',
          reason: 'UNKNOWN_SCHEME',
          effect: 'PORTFOLIO_REJECTED',
          sourceText: 'Demo Fund With An Unknown Name',
          dataDate: null,
          firstSeenAt: '2026-12-10T06:00:00Z',
          lastSeenAt: '2026-12-24T06:00:00Z',
          runId: 39,
          fileId: 7,
          fileName: 'demo-portfolio-november.xlsx',
        }
      : {
          provider: 'DEMO_FEED',
          key: 'DEMO9',
          reason: 'UNKNOWN_SECURITY',
          effect: null,
          sourceText: null,
          dataDate: '2026-12-24',
          firstSeenAt: '2026-12-24T04:00:00Z',
          lastSeenAt: '2026-12-24T09:00:00Z',
          runId: 40,
          fileId: null,
          fileName: null,
        },
  ]);

export const providerList = () => ({
  data: [
    {
      code: 'DEMO_NAVS',
      name: 'Demo NAV source',
      demo: false,
      inUse: true,
      delayMinutes: null,
      rights: ['STORE'],
      rightsEndOn: null as string | null,
      evidenceUrl: 'https://example.com/permission' as string | null,
      reviewer: 'test-operator',
      reviewedOn: '2026-12-20',
      settings: [
        { provider: 'DEMO_NAVS', variable: 'DEMO_USERNAME', secret: false, state: 'SET' },
        { provider: 'DEMO_NAVS', variable: 'DEMO_PASSPHRASE', secret: true, state: 'PLACEHOLDER' },
      ],
    },
    {
      code: 'DEMO_FEED',
      name: 'Demo price simulation',
      demo: true,
      inUse: true,
      delayMinutes: 15,
      rights: ['STORE', 'DISPLAY', 'DERIVE'],
      rightsEndOn: null,
      evidenceUrl: null,
      reviewer: null,
      reviewedOn: null,
      settings: [],
    },
  ],
});

export const auditLog = () =>
  listOf([
    {
      id: 12,
      at: '2026-12-24T09:00:00Z',
      actor: 'test-operator',
      action: 'RUN_JOB',
      target: 'OFFICIAL_NAV',
      outcome: 'FAILED',
      details: { runId: 41 },
      requestId: 'a0000000-0000-4000-8000-000000000012',
    },
    {
      id: 11,
      at: '2026-12-24T08:00:00Z',
      actor: 'token',
      action: 'SOME_NEW_ACTION',
      target: null,
      outcome: 'DONE',
      details: null,
      requestId: null,
    },
  ]);

/** The answer of every admin address that a page reads. */
export function adminBody(address: string, session: unknown = operator): unknown {
  const { pathname, searchParams } = new URL(address, 'http://localhost');
  const path = pathname.split('/admin')[1];
  if (path === '/session') return session;
  if (path === '/overview') return overview();
  if (path === '/metrics') return metrics();
  if (path === '/jobs') return jobList();
  if (path === '/runs') return runList();
  if (path === '/rejected-data') return rejectedData(searchParams.get('kind') ?? '');
  if (path === '/providers') return providerList();
  if (path === '/audit-log') return auditLog();
  throw new Error(`No fixture for ${address}`);
}
