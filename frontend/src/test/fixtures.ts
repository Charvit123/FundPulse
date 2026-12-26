// Used by the browser tests too, so this file must not import application code.

/** A test fixture in the shape of GET /api/v1/market-data/status. The values are invented. */
export const demoStatus = {
  demo: true,
  source: 'Simulated prices',
  attribution: 'Simulated',
  delayMinutes: 15,
  status: 'DELAYED',
  unavailableReason: null,
  message: 'Simulated data, not real market prices.',
  marketOpen: true,
  pricesAsOf: '2026-12-24T08:50:00Z',
  receivedAt: '2026-12-24T09:05:00Z',
};

/** Test fixtures in the shape of the fund endpoints. Every name and code is invented. */
const meta = {
  demo: true,
  sources: [{ name: 'Test fixture', attribution: null, delayMinutes: null }],
  disclaimerCode: null,
};

export const alphaFund = {
  name: 'Demo Alpha Large Cap Fund',
  amc: { code: 'demo-alpha', name: 'Demo Alpha Mutual Fund' },
  category: { code: 'large-cap', group: 'Equity Scheme', name: 'Large Cap Fund' },
  benchmark: 'Demo 100 TRI',
  status: 'ACTIVE',
  plans: [
    { schemeCode: 'DEMO-101', plan: 'DIRECT', option: 'GROWTH', optionText: 'Growth Option' },
    { schemeCode: 'DEMO-102', plan: 'REGULAR', option: 'IDCW', optionText: 'Monthly IDCW' },
  ],
};

export const betaFund = {
  name: 'Demo Beta Series 1',
  amc: { code: 'demo-beta', name: 'Demo Beta Mutual Fund' },
  category: null,
  status: 'MERGED',
  plans: [{ schemeCode: 'DEMO-201', plan: null, option: null, optionText: null }],
};

export const fundList = (data: unknown[], totalElements = data.length) => ({
  data,
  page: { number: 0, size: 25, totalElements },
  meta: data.length > 0 ? meta : { ...meta, demo: false, sources: [] },
});

export const amcList = { data: [alphaFund.amc, betaFund.amc], meta };
export const categoryList = { data: [alphaFund.category], meta };

/** Invented NAVs in the shape of the official NAV endpoints. */
export const alphaNav = {
  value: '31.4000',
  navDate: '2026-12-24',
  corrected: false,
  sourcePublishedAt: '2026-12-24T15:00:00Z',
  receivedAt: '2026-12-24T15:30:00Z',
};

export const latestNav = (officialNav: unknown = alphaNav, late: boolean | null = false) => ({
  data: {
    schemeCode: 'DEMO-101',
    currency: 'INR',
    officialNav,
    expectedNavDate: '2026-12-24',
    late,
  },
  meta: officialNav ? meta : { ...meta, demo: false, sources: [] },
});

export const navHistory = (data: unknown[], totalElements = data.length) => ({
  data,
  page: { number: 0, size: 25, totalElements },
  meta,
});

/** Invented returns in the shape of the performance endpoints. */
const noReturn = (period: string, unavailableReason: string) => ({
  period,
  startNav: null,
  endNav: null,
  returnPercent: null,
  annualisedReturnPercent: null,
  includesLargeNavChange: false,
  unavailableReason,
});

export const periodReturn = (
  period: string,
  start: string,
  returnPercent: string,
  annualisedReturnPercent: string | null = null,
) => ({
  ...noReturn(period, ''),
  startNav: { navDate: start, value: '20.00' },
  endNav: { navDate: '2026-12-24', value: '24.0000' },
  returnPercent,
  annualisedReturnPercent,
  unavailableReason: null,
});

const alphaPeriods = [
  periodReturn('1W', '2026-12-17', '0.0000'),
  periodReturn('1M', '2026-11-24', '-1.2345'),
  noReturn('3M', 'NO_NAV_NEAR_START'),
  periodReturn('6M', '2026-06-24', '4.1250'),
  periodReturn('1Y', '2025-12-24', '12.5000'),
  periodReturn('3Y', '2023-12-22', '20.0000', '6.2482'),
  noReturn('5Y', 'NOT_ENOUGH_HISTORY'),
  noReturn('10Y', 'NOT_ENOUGH_HISTORY'),
];

export const performance = {
  data: {
    schemeCode: 'DEMO-101',
    firstNavDate: '2023-12-22',
    endDate: '2026-12-24',
    unavailableReason: null,
    periods: [
      periodReturn('1D', '2026-12-23', '0.4950'),
      ...alphaPeriods,
      periodReturn('SINCE_FIRST_NAV', '2023-12-22', '20.0000', '6.2482'),
    ],
  },
  meta,
};

export const noPerformance = (unavailableReason: string) => ({
  data: { firstNavDate: null, endDate: null, unavailableReason, periods: [] },
  meta: { ...meta, demo: false, sources: [] },
});

export const comparedPerformance = (warnings: string[] = []) => ({
  data: {
    endDate: '2026-12-24',
    warnings,
    plans: [
      {
        schemeCode: 'DEMO-101',
        firstNavDate: '2023-12-22',
        unavailableReason: null,
        periods: alphaPeriods,
      },
      { schemeCode: 'DEMO-201', firstNavDate: null, unavailableReason: 'NO_NAV', periods: [] },
    ],
  },
  meta,
});

export const rollingReturns = {
  data: {
    window: '1Y',
    annualised: false,
    unavailableReason: null,
    skipped: 2,
    minimumPercent: '-10.0000',
    medianPercent: '7.5000',
    maximumPercent: '20.0000',
    largeNavChanges: [],
    returns: [
      { startDate: '2025-12-22', endDate: '2026-12-22', returnPercent: '-10.0000' },
      { startDate: '2025-12-23', endDate: '2026-12-23', returnPercent: '7.5000' },
      { startDate: '2025-12-23', endDate: '2026-12-24', returnPercent: '20.0000' },
    ],
  },
  meta,
};

export const dailyNavs = {
  data: [
    {
      navDate: '2026-12-24',
      value: '24.0000',
      previousNavDate: '2026-12-22',
      returnPercent: '0.4950',
      largeNavChange: false,
      unavailableReason: null,
    },
    {
      navDate: '2026-12-22',
      value: '23.88',
      previousNavDate: null,
      returnPercent: null,
      largeNavChange: false,
      unavailableReason: 'NOT_ENOUGH_HISTORY',
    },
  ],
  page: { number: 0, size: 25, totalElements: 60 },
  meta,
};

export const navSeries = {
  data: [
    { navDate: '2025-06-02', value: '21.10' },
    { navDate: '2026-11-02', value: '22.40' },
    { navDate: '2026-12-21', value: '23.7' },
    { navDate: '2026-12-22', value: '23.88' },
    { navDate: '2026-12-24', value: '24.0000' },
  ],
  meta,
};

/** Invented portfolios in the shape of the holdings endpoints. */
export const disclosure = (asOfDate: string) => ({
  asOfDate,
  publishedOn: '2026-12-08',
  receivedAt: '2026-12-09T05:00:00Z',
  sourceUrl: 'https://alpha.example/portfolio',
  revised: false,
  holdingCount: 5,
  statedTotalPercent: '100.0000',
});

const holding = (name: string | null, weightPercent: string | null, rest: object = {}) => ({
  name,
  isin: null,
  statedIsin: null,
  assetClass: 'EQUITY',
  section: 'Equity',
  industry: null,
  rating: null,
  quantity: null,
  marketValue: null,
  weightPercent,
  weightText: weightPercent,
  stockMatch: 'NOT_APPLICABLE',
  symbol: null,
  ...rest,
});

export const portfolio = (asOfDate = '2026-11-30', change: object = {}) => ({
  data: {
    schemeCode: 'DEMO-101',
    currency: 'INR',
    disclosure: disclosure(asOfDate),
    unavailableReason: null,
    latestAsOfDate: '2026-11-30',
    ageDays: 26,
    overdue: false,
    summary: {
      totalPercent: '99.7000',
      assetClasses: [
        { name: 'EQUITY', weightPercent: '90.2000', holdings: 3 },
        { name: 'DEBT', weightPercent: '10.0000', holdings: 1 },
        { name: 'CASH', weightPercent: '-0.5000', holdings: 1 },
      ],
      industries: [
        { name: 'Banks', weightPercent: '60.1000', holdings: 2 },
        { name: null, weightPercent: '30.1000', holdings: 1 },
      ],
    },
    holdings: [
      holding('Demo Bank Limited', '60.1000', {
        isin: 'INE000X01014',
        statedIsin: 'INE000X01014',
        industry: 'Banks',
        quantity: '100000',
        marketValue: '502550000',
        stockMatch: 'MATCHED',
        symbol: 'DEMOBANK',
      }),
      holding('Demo Software Limited', '30.1000', {
        statedIsin: 'INE000X01099',
        stockMatch: 'INVALID_ISIN',
      }),
      holding('7.5% Demo Bond 2030', '10.0000', { assetClass: 'DEBT', rating: 'DEMO AAA' }),
      holding('Net payables', '-0.5000', { assetClass: 'CASH' }),
      holding('Demo Tiny Limited', null, {
        industry: 'Banks',
        weightText: '^',
        stockMatch: 'NO_ISIN',
      }),
    ],
    ...change,
  },
  meta,
});

export const noPortfolio = (unavailableReason: string) =>
  portfolio('2026-11-30', {
    disclosure: null,
    unavailableReason,
    latestAsOfDate: null,
    ageDays: null,
    summary: null,
    holdings: [],
  });

export const disclosureHistory = {
  data: [disclosure('2026-11-30'), disclosure('2026-10-31')],
  page: { number: 0, size: 100, totalElements: 2 },
  meta,
};

/** Invented estimates in the shape of the indicative NAV endpoints. */
const estimateMeta = { ...meta, disclaimerCode: 'INAV_STANDARD' };

export const estimateBasis = {
  tradeDate: '2026-12-24',
  valuationAt: '2026-12-24T08:50:00Z',
  calculatedAt: '2026-12-24T09:05:20Z',
  freshness: 'DELAYED',
  sessionEnded: false,
  priceDelayMinutes: 15,
  oldestPriceAt: '2026-12-24T08:41:00Z',
  newestPriceAt: '2026-12-24T08:50:00Z',
  portfolioDate: '2026-11-30',
  weightBasis: 'UPDATED',
  coveragePercent: '91.9999',
  equityPercent: '95.0000',
  cashPercent: '4.0000',
  otherPercent: '1.0000',
  pricedHoldings: 2,
  unpricedHoldings: 2,
};

/** 31.2500 moved by 0.9815% is 31.55671875. */
export const alphaEstimate = {
  schemeCode: 'DEMO-101',
  methodologyVersion: 'EQ-1',
  status: 'PARTIAL',
  reason: null,
  basis: estimateBasis,
  estimatedMovement: {
    changePercent: '0.9815',
    fromPricedPercent: '0.9030',
    assumedPercent: '0.0785',
  },
  officialNav: { value: '31.2500', navDate: '2026-12-23' },
  indicativeNav: { currency: 'INR', value: '31.5567', change: '0.3067' },
  indicativeNavUnavailableReason: null,
};

export const noEstimate = (status: string, reason: string, schemeCode = 'DEMO-201') => ({
  ...alphaEstimate,
  schemeCode,
  status,
  reason,
  basis: status === 'WITHHELD' ? { ...estimateBasis, coveragePercent: '60.0000' } : null,
  estimatedMovement: null,
  officialNav: null,
  indicativeNav: null,
});

/** The browser does not read the shares in this answer. They come from the contributions. */
export const estimateDetail = (estimate: object = alphaEstimate) => ({
  data: { estimate, holdings: [] },
  meta: estimateMeta,
});

const contributingShare = (name: string, weightPercent: string, rest: object) => ({
  name,
  isin: 'INE000X01014',
  symbol: null,
  disclosedWeightPercent: weightPercent,
  weightPercent,
  price: null,
  priceAt: null,
  previousClose: null,
  changePercent: null,
  contributionPercent: null,
  problem: null,
  ...rest,
});

const bank = contributingShare('Demo Bank Limited', '58.7000', {
  symbol: 'DEMOBANK',
  disclosedWeightPercent: '57.2500',
  price: '510.00',
  priceAt: '2026-12-24T08:50:00Z',
  previousClose: '500.00',
  changePercent: '2.0000',
  contributionPercent: '1.17400000',
});
const flat = contributingShare('Demo Flat Limited', '1.6000', {
  price: '75.00',
  priceAt: '2026-12-24T08:50:00Z',
  previousClose: '75.00',
  changePercent: '0.0000',
  contributionPercent: '0.00000000',
});
const software = contributingShare('Demo Software Limited', '27.1000', {
  symbol: 'DEMOSOFT',
  price: '1980.00',
  priceAt: '2026-12-24T08:41:00Z',
  previousClose: '2000.00',
  changePercent: '-1.0000',
  contributionPercent: '-0.27100000',
});
const missingShares = [
  contributingShare('Demo Steel Limited', '6.2000', { problem: 'STALE_PRICE', price: '90.00' }),
  contributingShare('Demo Tiny Limited', '1.4000', { isin: null, problem: 'NO_ISIN' }),
];

const industryPart = (
  name: string,
  [pricedHoldings, unpricedHoldings]: [number, number],
  weightPercent: string,
  pricedWeightPercent: string,
  contributionPercent: string | null,
  changePercent: string | null,
) => ({
  name,
  pricedHoldings,
  unpricedHoldings,
  weightPercent,
  pricedWeightPercent,
  contributionPercent,
  changePercent,
});

/** 87.4% with a price moved 0.9030 / 87.4% = 1.0332%. The same for the other 7.6% is 0.0785. */
export const contributions = (change: object = {}) => ({
  data: {
    estimate: alphaEstimate,
    unavailableReason: null,
    totals: {
      positivePercent: '1.17400000',
      negativePercent: '-0.27100000',
      assumedPercent: '0.07852174',
      totalPercent: '0.98152174',
      movementPercent: '0.98152174',
      differencePercent: '0.00000000',
      tolerancePercent: '0.00000004',
      assumedChangePercent: '1.0332',
      missingWeightPercent: '7.6000',
    },
    topPositive: [bank],
    topNegative: [software],
    others: { holdings: 1, contributionPercent: '0.00000000' },
    contributions: [bank, flat, software],
    missing: missingShares,
    industriesComplete: true,
    industries: [
      industryPart('Banks', [1, 0], '58.7000', '58.7000', '1.17400000', '2.0000'),
      industryPart('Consumer Durables', [1, 1], '3.0000', '1.6000', '0.00000000', null),
      industryPart('IT - Software', [1, 0], '27.1000', '27.1000', '-0.27100000', '-1.0000'),
      industryPart('Steel', [0, 1], '6.2000', '0.0000', null, null),
    ],
    ...change,
  },
  meta: estimateMeta,
});

export const noContributions = (unavailableReason: string, estimate: object = alphaEstimate) =>
  contributions({
    estimate,
    unavailableReason,
    totals: null,
    topPositive: [],
    topNegative: [],
    others: null,
    contributions: [],
    industriesComplete: false,
    industries: [],
  });

const storedEstimate = (time: string, changePercent: string | null) => ({
  valuationAt: `2026-12-24T${time}:00Z`,
  status: changePercent ? 'PARTIAL' : 'WITHHELD',
  changePercent,
  coveragePercent: changePercent ? '91.9999' : '60.0000',
});

export const estimateDay = {
  data: {
    schemeCode: 'DEMO-101',
    methodologyVersion: 'EQ-1',
    tradeDate: '2026-12-24',
    unavailableReason: null,
    estimates: [
      storedEstimate('08:20', '-0.1200'),
      storedEstimate('08:25', '0.1500'),
      storedEstimate('08:30', '0.4100'),
      storedEstimate('08:35', null),
      storedEstimate('08:40', '0.7000'),
      storedEstimate('08:45', '0.8800'),
      storedEstimate('08:50', '0.9815'),
    ],
  },
  meta: estimateMeta,
};

export const estimates = (...list: object[]) => ({ data: list, meta: estimateMeta });

const riskMetric = (
  metric: string,
  value: string | null,
  observations: number,
  unavailableReason: string | null = null,
) => ({
  metric,
  unit: ['SHARPE_RATIO', 'SORTINO_RATIO', 'BETA'].includes(metric) ? 'RATIO' : 'PERCENT',
  value,
  observations,
  unavailableReason,
});

const drawdown = {
  percent: '-14.2718',
  peakDate: '2024-09-26',
  lowDate: '2025-03-04',
  recoveredDate: null as string | null,
};

/** Without benchmark levels and a risk-free rate, as it is until a source is approved. */
export function riskPeriods(withReferences = false) {
  const others = (hasThreeYears: boolean, returns: number) => {
    const needsRate = (metric: string, value: string, missing = 'RISK_FREE_RATE_MISSING') =>
      withReferences && hasThreeYears
        ? riskMetric(metric, value, returns)
        : riskMetric(metric, null, 0, withReferences ? 'PERIOD_TOO_SHORT' : missing);
    const needsBenchmark = (metric: string, value: string) =>
      withReferences
        ? riskMetric(metric, value, returns)
        : riskMetric(metric, null, 0, 'BENCHMARK_DATA_MISSING');
    return [
      needsRate('SHARPE_RATIO', '0.7412'),
      needsRate('SORTINO_RATIO', '1.1290'),
      needsRate('ALPHA', '-0.8514', 'BENCHMARK_DATA_MISSING'),
      needsBenchmark('BETA', '0.9421'),
      needsBenchmark('TRACKING_ERROR', '3.1870'),
    ];
  };
  const period = (name: string, startDate: string, expectedReturns: number, rest: object) => ({
    period: name,
    startDate,
    endDate: '2026-12-18',
    expectedReturns,
    includesLargeNavChange: false,
    ...rest,
  });
  return [
    period('1Y', '2025-12-19', 52, {
      metrics: [
        riskMetric('STANDARD_DEVIATION', '11.0830', 50),
        riskMetric('MAXIMUM_DRAWDOWN', '-6.4021', 246),
        ...others(false, 50),
      ],
      maximumDrawdown: { ...drawdown, percent: '-6.4021', peakDate: '2026-02-10' },
    }),
    period('3Y', '2023-12-22', 156, {
      metrics: [
        riskMetric('STANDARD_DEVIATION', '13.4127', 154),
        riskMetric('MAXIMUM_DRAWDOWN', '-14.2718', 738),
        ...others(true, 154),
      ],
      maximumDrawdown: drawdown,
    }),
    period('5Y', '2021-12-24', 260, {
      metrics: [
        'STANDARD_DEVIATION',
        'MAXIMUM_DRAWDOWN',
        'SHARPE_RATIO',
        'SORTINO_RATIO',
        'ALPHA',
        'BETA',
        'TRACKING_ERROR',
      ].map((metric) => riskMetric(metric, null, 0, 'NOT_ENOUGH_HISTORY')),
      maximumDrawdown: null,
    }),
  ] as {
    period: string;
    startDate: string;
    endDate: string;
    expectedReturns: number;
    includesLargeNavChange: boolean;
    metrics: ReturnType<typeof riskMetric>[];
    maximumDrawdown: typeof drawdown | null;
  }[];
}

const riskAssumptions = (withReferences: boolean) => ({
  methodologyVersion: 'RISK-1',
  returnFrequency: 'WEEKLY',
  periodsPerYear: 52,
  riskFreeRateName: withReferences ? 'Demo bill, 91 days' : null,
});

const riskPlan = (schemeCode: string, withReferences: boolean) => ({
  schemeCode,
  firstNavDate: '2023-12-01',
  benchmark: 'Demo 100 TRI' as string | null,
  benchmarkAvailable: withReferences,
  unavailableReason: null as string | null,
  periods: riskPeriods(withReferences),
});

/** Invented figures in the shape of the risk endpoints. */
export const fundRisk = (withReferences = false, change: object = {}) => ({
  data: {
    assumptions: riskAssumptions(withReferences),
    plan: { ...riskPlan('DEMO-101', withReferences), ...change },
  },
  meta: { ...meta, disclaimerCode: 'PAST_PERFORMANCE' },
});

export const comparedRisk = (period = '3Y', withReferences = false, warnings: string[] = []) => ({
  data: {
    assumptions: riskAssumptions(withReferences),
    warnings,
    plans: [
      {
        ...riskPlan('DEMO-101', withReferences),
        periods: riskPeriods(withReferences).filter((item) => item.period === period),
      },
      {
        ...riskPlan('DEMO-201', withReferences),
        firstNavDate: null,
        unavailableReason: 'NO_NAV',
        periods: [],
      },
    ],
  },
  meta: { ...meta, disclaimerCode: 'PAST_PERFORMANCE' },
});

/** One value for each weekday of three years, with one long fall that is not over. */
export function falls(period = '3Y') {
  const points: { navDate: string; percent: string }[] = [];
  const years = { '1Y': 1, '3Y': 3, '5Y': 5 }[period] ?? 3;
  const end = Date.UTC(2026, 11, 18);
  const days = years * 364;
  for (let back = days; back >= 0; back--) {
    const date = new Date(end - back * 86_400_000);
    if (date.getUTCDay() % 6 === 0) continue;
    const done = 1 - back / days;
    const deep = 14.2718 * Math.max(0, 1 - Math.abs(done - 0.4) / 0.35);
    const ripple = 1.6 * Math.abs(Math.sin(done * 40));
    const fall = Math.min(14.2718, deep + ripple * (deep > 0 ? 0.6 : 1));
    points.push({
      navDate: date.toISOString().slice(0, 10),
      percent: fall < 0.00005 ? '0.0000' : `-${fall.toFixed(4)}`,
    });
  }
  return {
    data: {
      schemeCode: 'DEMO-101',
      methodologyVersion: 'RISK-1',
      period,
      available: period !== '5Y',
      maximumDrawdown: period === '5Y' ? null : drawdown,
      falls: period === '5Y' ? [] : points,
    },
    meta: { ...meta, disclaimerCode: 'PAST_PERFORMANCE' },
  };
}

/** Invented comparisons in the shape of the comparison endpoints. The second of every fund has no returns. */
const comparedFund = (schemeCode: string, index: number) => ({
  schemeCode,
  name:
    ['Demo Alpha Large Cap Fund', 'Demo Beta Flexi Cap Fund'][index] ?? `Demo Fund ${index + 1}`,
  amc: index === 1 ? betaFund.amc : alphaFund.amc,
  category: index === 1 ? null : alphaFund.category,
  benchmark: index === 1 ? null : 'Demo 100 TRI',
  plan: index === 1 ? 'REGULAR' : 'DIRECT',
  option: index === 1 ? 'IDCW' : 'GROWTH',
  planText: null,
  optionText: null,
  ended: false,
  officialNav: { navDate: '2026-12-24', value: `${24 + index}.0000` },
  returns:
    index === 1
      ? { firstNavDate: null, unavailableReason: 'PAYOUT_DATA_MISSING', periods: [] }
      : {
          firstNavDate: '2023-12-22',
          unavailableReason: null,
          periods: alphaPeriods.map(({ startNav, endNav, ...period }) => ({
            ...period,
            startDate: startNav?.navDate ?? null,
            endDate: endNav?.navDate ?? null,
          })),
        },
  risk:
    index === 1
      ? { unavailableReason: 'PAYOUT_DATA_MISSING', periods: [] }
      : {
          unavailableReason: null,
          periods: riskPeriods().map(({ period, startDate, endDate, metrics }) => ({
            period,
            startDate,
            endDate,
            standardDeviationPercent: metrics[0]!.value,
            maximumDrawdownPercent: metrics[1]!.value,
            includesLargeNavChange: false,
            unavailableReason: metrics[0]!.unavailableReason,
          })),
        },
  portfolio: {
    asOfDate: '2026-11-30',
    ageDays: 26,
    overdue: false,
    unavailableReason: null,
    holdings: 42,
    holdingsWithoutWeight: index,
    securities: 40,
    largestPercent: '8.0000',
    topTenPercent: '46.5000',
    equityWithoutIsinPercent: index === 1 ? '1.5000' : '0.0000',
    topHoldings: [
      { name: 'Demo Bank Limited', isin: 'INE000X01014', weightPercent: '8.0000' },
      { name: 'Demo Software Limited', isin: 'INE000X01022', weightPercent: '5.0000' },
    ],
    industries:
      index === 1
        ? [
            { name: 'BANKS', weightPercent: '31.0000' },
            { name: 'Computers', weightPercent: '12.0000' },
          ]
        : [
            { name: 'Banks', weightPercent: '28.0000' },
            { name: 'IT - Software', weightPercent: '14.0000' },
          ],
  },
});

export function comparison(codes: readonly string[], change: object = {}) {
  return {
    data: {
      fields: ['OFFICIAL_NAV', 'RETURNS', 'RISK', 'PORTFOLIO', 'OVERLAP'],
      returnsMethodologyVersion: 'PERF-1',
      riskMethodologyVersion: 'RISK-1',
      portfolioMethodologyVersion: 'PORT-2',
      returnsEndDate: '2026-12-24',
      warnings: ['DIFFERENT_PLANS', 'UNKNOWN_DETAILS', 'DIFFERENT_INDUSTRY_NAMES'],
      unknownSchemeCodes: [] as string[],
      funds: codes.map(comparedFund),
      overlaps: codes.flatMap((first, index) =>
        codes.slice(index + 1).map((second, step) => ({
          firstSchemeCode: first,
          secondSchemeCode: second,
          overlapPercent: `${7 + index * 10 + step}.0000`,
          unavailableReason: null,
          sameFund: false,
          commonStocks: 2,
          commonStocksWithoutWeight: 0,
          largestCommonStocks: [
            {
              name: 'Demo Bank Limited',
              isin: 'INE000X01014',
              firstWeightPercent: '8.0000',
              secondWeightPercent: '7.0000',
            },
          ],
        })),
      ),
      unsupportedFields: [
        { field: 'AUM', reason: 'NO_APPROVED_SOURCE' },
        { field: 'BENCHMARK_RISK', reason: 'INDEX_DATA_NOT_LICENSED' },
        { field: 'RISK_ADJUSTED_RETURN', reason: 'NO_APPROVED_SOURCE' },
      ],
      ...change,
    },
    meta: { ...meta, disclaimerCode: 'PAST_PERFORMANCE' },
  };
}

/** Invented weights of shares in up to five funds, from which the overlap below is worked out. */
const overlapShares: [name: string, isin: string, weights: (number | null)[]][] = [
  ['Demo Bank Limited', 'INE000X01014', [9.4, 8.1, 6.2, 0, 7.5]],
  ['Demo Software Limited', 'INE000X01022', [7.2, 5.6, 0, 8.8, 4.1]],
  ['Demo Energy Limited', 'INE000X01030', [6.1, 7.9, 3.3, 0, 0]],
  ['Demo Motors Limited', 'INE000X01048', [4.8, 2.2, 0, 5.1, 3.6]],
  ['Demo Pharma Limited', 'INE000X01055', [3.5, 0, 6.7, 4.4, 0]],
  ['Demo Telecom Limited', 'INE000X01063', [3.1, 3.4, 0, 0, 5.2]],
  ['Demo Cement Limited', 'INE000X01071', [2.6, 1.2, 2.9, 0, 0]],
  ['Demo Consumer Products and Household Goods Limited', 'INE000X01089', [2.2, 0, 0, 3.7, 2.4]],
  ['Demo Tiny Limited', 'INE000X01097', [0.4, null, 0, 0, 0]],
];
const overlapSectors: [name: string, weights: number[]][] = [
  ['Banks', [24.5, 21.3, 18.2, 6.1, 26.4]],
  ['IT - Software', [13.4, 9.8, 4.4, 19.6, 8.2]],
  ['Petroleum Products', [8.1, 9.9, 5.2, 0, 3.1]],
  ['Automobiles', [6.6, 4.3, 0, 8.8, 5.7]],
];
const four = (value: number) => value.toFixed(4);
const totalOf = (values: number[]) => four(values.reduce((sum, value) => sum + value, 0));

function sharedOf(rows: { name: string; isin?: string; one: number; other: number }[]) {
  return rows
    .filter(({ one, other }) => one > 0 && other > 0)
    .sort((a, b) => Math.min(b.one, b.other) - Math.min(a.one, a.other))
    .map(({ name, isin, one, other }) => ({
      ...(isin && { isin }),
      name,
      firstWeightPercent: four(one),
      secondWeightPercent: four(other),
      sharedPercent: four(Math.min(one, other)),
    }));
}

const overlapPair = (first: string, second: string, one: number, other: number) => {
  const stocks = sharedOf(
    overlapShares.map(([name, isin, weights]) => ({
      name,
      isin,
      one: weights[one] ?? 0,
      other: weights[other] ?? 0,
    })),
  );
  const sectors = sharedOf(
    overlapSectors.map(([name, weights]) => ({ name, one: weights[one]!, other: weights[other]! })),
  );
  return {
    firstSchemeCode: first,
    secondSchemeCode: second,
    sameFund: false,
    overlapPercent: totalOf(stocks.map(({ sharedPercent }) => Number(sharedPercent))) as
      string | null,
    unavailableReason: null as string | null,
    firstInCommonPercent: totalOf(stocks.map((stock) => Number(stock.firstWeightPercent))),
    secondInCommonPercent: totalOf(stocks.map((stock) => Number(stock.secondWeightPercent))),
    commonStocksWithoutWeight: one === 0 && other === 1 ? 1 : 0,
    commonStocks: stocks,
    sectorOverlapPercent: totalOf(sectors.map(({ sharedPercent }) => Number(sharedPercent))),
    commonSectors: sectors,
  };
};

/** Two to five invented funds in the shape of the overlap endpoint. */
export function overlap(codes: readonly string[], change: object = {}) {
  return {
    data: {
      methodologyVersion: 'PORT-2',
      warnings: ['DIFFERENT_PORTFOLIO_DATES', 'DIFFERENT_INDUSTRY_NAMES'],
      unknownSchemeCodes: [] as string[],
      funds: codes.map((schemeCode, index) => {
        const { name, amc, category, plan, option } = comparedFund(schemeCode, index);
        return {
          schemeCode,
          name,
          amcName: amc.name,
          categoryName: category?.name ?? null,
          plan,
          option,
          planText: null,
          optionText: null,
          ended: false,
          portfolio: {
            asOfDate: index === 1 ? '2026-10-31' : '2026-11-30',
            ageDays: index === 1 ? 56 : 26,
            overdue: index === 1,
            unavailableReason: null,
            holdings: 44,
            holdingsWithoutWeight: index === 1 ? 1 : 0,
            securities: 42 + index,
            largestPercent: '9.4000',
            topFivePercent: '31.0000',
            topTenPercent: '46.5000',
            equityWithoutIsinPercent: index === 1 ? '1.5000' : '0.0000',
            industries: overlapSectors
              .filter(([, weights]) => weights[index]! > 0)
              .map(([sector, weights]) => ({ name: sector, weightPercent: four(weights[index]!) })),
          },
        };
      }),
      pairs: codes.flatMap((first, one) =>
        codes.slice(one + 1).map((second, step) => overlapPair(first, second, one, one + 1 + step)),
      ),
      sharedStocks: overlapShares
        .map(([name, isin, weights]) => {
          const holdings = codes.map((_, index) => {
            const weight = weights[index];
            return { held: weight !== 0, weightPercent: weight ? four(weight) : null };
          });
          return { name, isin, holdings, heldBy: holdings.filter(({ held }) => held).length };
        })
        .filter(({ heldBy }) => heldBy > 1)
        .sort((a, b) => b.heldBy - a.heldBy)
        .map((stock) => ({
          ...stock,
          events:
            stock.isin === 'INE000X01071'
              ? [
                  {
                    isin: 'INE000X01006',
                    kind: 'ISIN_CHANGED',
                    effectiveOn: '2026-11-12',
                    successorIsin: stock.isin,
                  },
                ]
              : [],
        })),
      ...change,
    },
    meta,
  };
}

const holdingChange = (
  change: string,
  name: string,
  isin: string,
  weights: [string | null, string | null, string | null],
  rest: object = {},
) => ({
  change,
  isin,
  name,
  earlierName: null,
  assetClass: 'EQUITY',
  industry: 'Banks',
  earlierWeightPercent: weights[0],
  laterWeightPercent: weights[1],
  differencePoints: weights[2],
  earlierQuantity: null,
  laterQuantity: null,
  quantityChange: null,
  events: [],
  possiblySameAsIsin: null,
  ...rest,
});

const groupChange = (
  change: string,
  name: string | null,
  weights: [string | null, string | null, string | null],
) => ({
  change,
  name,
  earlierWeightPercent: weights[0],
  laterWeightPercent: weights[1],
  differencePoints: weights[2],
});

/** What differs between two invented portfolios, in the shape of the changes endpoint. */
export function changes(from = '2026-10-31', to = '2026-11-30', change: object = {}) {
  const holdings = [
    holdingChange('NEW', 'Demo Motors Limited', 'INE000X01048', [null, '4.2000', null], {
      industry: 'Automobiles',
      laterQuantity: '40000',
    }),
    holdingChange('REMOVED', 'Demo Steel Limited', 'INE111X01011', ['3.1000', null, null], {
      industry: 'Ferrous Metals',
      earlierQuantity: '25000',
      possiblySameAsIsin: 'INE111X01029',
    }),
    holdingChange('NEW', 'Demo Steel Limited', 'INE111X01029', [null, '3.0000', null], {
      industry: 'Ferrous Metals',
      laterQuantity: '250000',
      possiblySameAsIsin: 'INE111X01011',
    }),
    holdingChange(
      'INCREASED',
      'Demo Bank Limited',
      'INE000X01014',
      ['8.0000', '9.5000', '1.5000'],
      {
        earlierQuantity: '100000',
        laterQuantity: '100000',
        quantityChange: 'SAME',
      },
    ),
    holdingChange(
      'DECREASED',
      'Demo Digital Limited',
      'INE000X01022',
      ['7.2500', '6.5000', '-0.7500'],
      {
        industry: 'IT - Software',
        earlierName: 'Demo Software Limited',
        earlierQuantity: '90000',
        laterQuantity: '80000',
        quantityChange: 'FEWER',
      },
    ),
    holdingChange(
      'DECREASED',
      'Demo Cement Limited',
      'INE000X01071',
      ['2.6000', '2.5000', '-0.1000'],
      {
        industry: 'Cement',
        earlierQuantity: '1000',
        laterQuantity: '5000',
        events: [
          {
            isin: 'INE000X01006',
            kind: 'ISIN_CHANGED',
            effectiveOn: '2026-11-12',
            successorIsin: 'INE000X01071',
          },
        ],
      },
    ),
    holdingChange('UNCHANGED', 'Demo Energy Limited', 'INE000X01030', [
      '5.0000',
      '5.0000',
      '0.0000',
    ]),
    holdingChange('UNKNOWN', 'Demo Tiny Limited', 'INE000X01097', ['0.0400', null, null]),
  ];
  return {
    data: {
      schemeCode: 'DEMO-101',
      methodologyVersion: 'PORT-2',
      earlier: disclosure(from),
      later: disclosure(to),
      unavailableReason: null,
      daysBetween: (Date.parse(to) - Date.parse(from)) / 86_400_000,
      counts: ['NEW', 'REMOVED', 'INCREASED', 'DECREASED', 'UNCHANGED', 'UNKNOWN'].map((kind) => ({
        change: kind,
        holdings: holdings.filter((item) => item.change === kind).length,
      })),
      holdings,
      earlierUnmatched: [],
      laterUnmatched: [
        {
          name: 'Demo Unlisted Limited',
          statedIsin: null,
          assetClass: 'EQUITY',
          weightPercent: '0.3000',
        },
      ],
      assetClasses: [
        groupChange('INCREASED', 'EQUITY', ['94.0000', '96.5000', '2.5000']),
        groupChange('DECREASED', 'CASH', ['6.0000', '3.5000', '-2.5000']),
      ],
      industries: [
        groupChange('INCREASED', 'Banks', ['24.0000', '25.5000', '1.5000']),
        groupChange('DECREASED', 'IT - Software', ['13.0000', '12.2500', '-0.7500']),
        groupChange('NEW', 'Automobiles', [null, '4.2000', null]),
        groupChange('REMOVED', 'Paper', ['1.1000', null, null]),
      ],
      ...change,
    },
    meta,
  };
}

export const noChanges = (unavailableReason: string) =>
  changes(undefined, undefined, {
    earlier: null,
    later: unavailableReason === 'NO_EARLIER_PORTFOLIO' ? disclosure('2026-11-30') : null,
    unavailableReason,
    daysBetween: null,
    counts: [],
    holdings: [],
    laterUnmatched: [],
    assetClasses: [],
    industries: [],
  });

const concentration = (
  sectors: number,
  largestName: string,
  largestPercent: string,
  topThreePercent: string,
) => ({ sectors, largestName, largestPercent, topThreePercent });

const sectorPortfolio = (change: object = {}) => ({
  asOfDate: '2026-11-30',
  ageDays: 26,
  overdue: false,
  unavailableReason: null as string | null,
  sharesPercent: '95.8000',
  unnamedPercent: '1.2000',
  sharesWithoutWeight: 0,
  concentration: concentration(8, 'Banks', '28.0000', '56.5000') as ReturnType<
    typeof concentration
  > | null,
  concentrationUnavailableReason: null as string | null,
  ...change,
});

const noSectorPortfolio = (unavailableReason: string) =>
  Object.fromEntries(
    Object.keys(sectorPortfolio()).map((key) => [
      key,
      key === 'unavailableReason' ? unavailableReason : null,
    ]),
  );

const fundSector = (
  name: string | null,
  earlier: string | null,
  weight: string | null,
  difference: string | null,
  change: string,
) => ({
  name,
  weightPercent: weight,
  earlierWeightPercent: earlier,
  change: change as string | null,
  differencePoints: difference,
});

/** The sectors of an invented portfolio, in the shape of the sector endpoint. */
export const fundSectors = (change: object = {}) => ({
  data: {
    schemeCode: 'DEMO-101',
    methodologyVersion: 'SECT-1',
    portfolio: sectorPortfolio(),
    earlierAsOfDate: '2026-10-31',
    sectors: [
      fundSector('Banks', '26.5000', '28.0000', '1.5000', 'INCREASED'),
      fundSector('IT - Software', '19.7000', '17.2000', '-2.5000', 'DECREASED'),
      fundSector('Petroleum Products', '11.3000', '11.3000', '0.0000', 'UNCHANGED'),
      fundSector('Pharmaceuticals and Biotechnology', '9.0000', '10.4000', '1.4000', 'INCREASED'),
      fundSector('Automobiles', null, '9.1000', null, 'NEW'),
      fundSector('Telecom - Services', '7.8000', '8.2000', '0.4000', 'INCREASED'),
      fundSector('Cement and Cement Products', '6.4000', '6.0000', '-0.4000', 'DECREASED'),
      fundSector('Personal Products', '4.9000', '4.4000', '-0.5000', 'DECREASED'),
      fundSector(null, '1.1000', '1.2000', '0.1000', 'INCREASED'),
      fundSector('Power', '5.2000', null, null, 'REMOVED'),
    ],
    ...change,
  },
  meta,
});

export const noSectors = (unavailableReason: string) =>
  fundSectors({
    portfolio: noSectorPortfolio(unavailableReason),
    earlierAsOfDate: null,
    sectors: [],
  });

/** The third of every fund has too many shares without a sector, and the fifth no portfolio. */
export function sectorComparison(codes: readonly string[], change: object = {}) {
  const weightOf = (weights: number[], index: number) =>
    index !== 4 && weights[index]! > 0 ? four(weights[index]!) : null;
  const disclosed = Math.min(codes.length, 4);
  return {
    data: {
      methodologyVersion: 'SECT-1',
      warnings: ['DIFFERENT_PORTFOLIO_DATES', 'DIFFERENT_INDUSTRY_NAMES'],
      unknownSchemeCodes: [] as string[],
      funds: codes.map((schemeCode, index) => {
        const { name, amc, category, plan, option } = comparedFund(schemeCode, index);
        return {
          schemeCode,
          name,
          amcName: amc.name,
          categoryName: category?.name ?? null,
          plan,
          option,
          planText: null,
          optionText: null,
          ended: false,
          portfolio:
            index === 4
              ? noSectorPortfolio('AMC_NOT_COVERED')
              : sectorPortfolio({
                  ...(index === 1 && { asOfDate: '2026-10-31', ageDays: 56, overdue: true }),
                  ...(index === 2
                    ? {
                        unnamedPercent: '9.0000',
                        concentration: null,
                        concentrationUnavailableReason: 'INDUSTRIES_INCOMPLETE',
                      }
                    : {
                        concentration: concentration(
                          20 + index,
                          'Banks',
                          four(overlapSectors[0]![1][index]!),
                          four(46.5 - index),
                        ),
                      }),
                }),
        };
      }),
      sectors: overlapSectors.map(([name, weights]) => {
        const weightPercents = codes.map((_, index) => weightOf(weights, index));
        const known = weightPercents.flatMap((weight) => (weight === null ? [] : [Number(weight)]));
        return {
          name,
          weightPercents,
          spreadPoints:
            known.length === disclosed ? four(Math.max(...known) - Math.min(...known)) : null,
        };
      }),
      ...change,
    },
    meta,
  };
}

export const growth = (codes: readonly string[]) => ({
  data: {
    methodologyVersion: 'PERF-1',
    period: 'MAX',
    startDate: '2026-12-21',
    endDate: '2026-12-24',
    plans: codes.map((schemeCode, index) =>
      index === 1
        ? {
            schemeCode,
            unavailableReason: 'PAYOUT_DATA_MISSING',
            includesLargeNavChange: false,
            points: [],
          }
        : {
            schemeCode,
            unavailableReason: null,
            includesLargeNavChange: false,
            points: [
              { navDate: '2026-12-21', value: '100.0000' },
              { navDate: '2026-12-22', value: `10${index}.5000` },
              { navDate: '2026-12-24', value: `11${index}.2500` },
            ].filter(({ navDate }) => index !== 2 || navDate !== '2026-12-22'),
          },
    ),
  },
  meta,
});

const mover = (code: string, name: string, changePercent: string, change: object = {}) => ({
  schemeCode: code,
  name,
  amcName: 'Demo Alpha Mutual Fund',
  categoryCode: 'large-cap',
  categoryName: 'Large Cap Fund',
  changePercent,
  coveragePercent: '99.5199',
  complete: true,
  portfolioDate: '2026-11-30',
  dayChangePercents: ['0.1000', '0.3000', null, changePercent],
  ...change,
});

const medianAt = (time: string, medianChangePercent: string) => ({
  valuationAt: `2026-12-24T${time}:00Z`,
  medianChangePercent,
  funds: 7,
});

export const marketEstimates = {
  demo: true,
  methodologyVersion: 'EQ-1',
  unavailableReason: null as string | null,
  basis: {
    tradeDate: '2026-12-24',
    valuationAt: '2026-12-24T08:50:00Z',
    calculatedAt: '2026-12-24T09:05:00Z',
    freshness: 'DELAYED',
    sessionEnded: false,
    priceDelayMinutes: 15,
    lowestCoveragePercent: '91.9999',
    medianCoveragePercent: '98.4000',
    oldestPortfolioDate: '2026-11-15',
    newestPortfolioDate: '2026-11-30',
  } as Record<string, unknown> | null,
  funds: { total: 9, up: 5, down: 2, unchanged: 0, withoutEstimate: 2 },
  withoutEstimate: [
    { reason: 'LOW_COVERAGE', funds: 1 },
    { reason: 'NO_PORTFOLIO', funds: 1 },
  ],
  direction: 'MOSTLY_UP' as string | null,
  medianChangePercent: '0.2712' as string | null,
  day: [
    medianAt('08:35', '0.0500'),
    medianAt('08:40', '-0.0800'),
    medianAt('08:45', '0.1900'),
    medianAt('08:50', '0.2712'),
  ],
  rises: [
    mover('DEMO-101', 'Demo Alpha Large Cap Fund', '0.9815'),
    mover('DEMO-111', 'Demo North Flexi Cap Fund', '0.7300', {
      amcName: 'Demo North Mutual Fund',
      categoryCode: 'flexi-cap',
      categoryName: 'Flexi Cap Fund',
      coveragePercent: '91.9999',
      complete: false,
    }),
    mover('DEMO-112', 'Demo East Mid Cap Fund', '0.4100'),
    mover('DEMO-113', 'Demo West Value Fund', '0.2712'),
  ],
  falls: [
    mover('DEMO-121', 'Demo Coastal Small Cap Fund', '-0.8800', {
      amcName: 'Demo Beta Mutual Fund',
    }),
    mover('DEMO-122', 'Demo South Small Cap Fund', '-0.1200'),
  ],
  sectors: {
    funds: 6,
    fundsWithoutSectors: 1,
    sectors: [
      ['Banks', 6, '24.5000', '0.9400'],
      ['IT - Software', 6, '14.2000', '-0.7100'],
      ['Petroleum Products', 5, '9.1000', '0.5800'],
      ['Pharmaceuticals', 5, '7.3000', '0.4100'],
      ['Finance', 4, '6.2000', null],
      ['Automobiles', 4, '5.8000', '0.0900'],
      ['Cement', 3, '3.1000', '-0.3700'],
      ['Power', 2, '1.4000', '0.0000'],
    ].map(([name, funds, averageWeightPercent, changePercent]) => ({
      name,
      funds,
      averageWeightPercent,
      changePercent,
    })),
  },
};

const marketCategory = (code: string, name: string, funds: number, medians: (string | null)[]) => ({
  code,
  group: 'Equity Scheme',
  name,
  funds,
  periods: ['1W', '1M', '3M', '6M', '1Y', '3Y', '5Y', '10Y'].map((period, index) => ({
    period,
    annualised: index > 4,
    medianReturnPercent: medians[index] ?? null,
    funds: medians[index] ? funds - (index > 4 ? 1 : 0) : 0,
    fundsWithLargeNavChange: code === 'small-cap' && period === '1Y' ? 1 : 0,
  })),
});

const marketMeta = { ...meta, disclaimerCode: 'INAV_STANDARD' };

/** The body of GET /api/v1/market/overview. */
export const marketOverview = (change: object = {}) => ({
  data: {
    createdAt: '2026-12-24T09:05:30Z',
    session: {
      date: '2026-12-24',
      state: 'OPEN',
      opensAt: '2026-12-24T03:45:00Z',
      closesAt: '2026-12-24T10:00:00Z',
      endsAt: '2026-12-24T10:10:00Z',
      holiday: null,
      next: { date: '2026-12-28', opensAt: '2026-12-28T03:45:00Z' },
    },
    notices: [
      { kind: 'FUNDS_WITHOUT_ESTIMATE', funds: 2 },
      { kind: 'NAVS_LATE', funds: 1 },
    ],
    estimates: marketEstimates,
    categories: {
      demo: true,
      methodologyVersion: 'PERF-1',
      disclaimerCode: 'PAST_PERFORMANCE',
      unavailableReason: null,
      endDate: '2026-12-23',
      categories: [
        marketCategory('flexi-cap', 'Flexi Cap Fund', 3, [
          '0.4000',
          '1.2000',
          '2.1000',
          '4.4000',
          '9.4400',
          '12.1000',
          '13.0000',
        ]),
        marketCategory('large-cap', 'Large Cap Fund', 5, [
          '0.3000',
          '0.9000',
          '1.8000',
          '4.0000',
          '9.5700',
          '11.2000',
          '12.4000',
        ]),
        marketCategory('small-cap', 'Small Cap Fund', 4, [
          '-0.8000',
          '-1.9000',
          '-3.0000',
          '-2.2000',
          '-4.1000',
          '15.8000',
        ]),
      ],
    },
    indices: { demo: false, unavailableReason: 'INDEX_DATA_NOT_LICENSED', indices: [] as object[] },
    freshness: {
      prices: {
        demo: true,
        source: 'Simulated prices',
        delayMinutes: 15,
        status: 'DELAYED',
        unavailableReason: null,
        pricesAsOf: '2026-12-24T08:50:00Z',
        receivedAt: '2026-12-24T09:05:00Z',
      },
      officialNavs: {
        newest: '2026-12-23',
        expected: '2026-12-23',
        upToDate: 11,
        late: 1,
        missing: 0,
      },
      portfolios: {
        newest: '2026-11-30',
        oldest: '2026-11-15',
        disclosed: 11,
        overdue: 0,
        missing: 1,
      },
    },
    ...change,
  },
  meta: marketMeta,
});

/** As it is until a list of real funds is loaded. */
export const emptyMarketOverview = (change: object = {}) =>
  marketOverview({
    notices: [],
    estimates: {
      ...marketEstimates,
      demo: false,
      unavailableReason: 'NO_SUPPORTED_FUNDS',
      basis: null,
      funds: { total: 0, up: 0, down: 0, unchanged: 0, withoutEstimate: 0 },
      withoutEstimate: [],
      direction: null,
      medianChangePercent: null,
      day: [],
      rises: [],
      falls: [],
      sectors: { funds: 0, fundsWithoutSectors: 0, sectors: [] },
    },
    categories: {
      demo: false,
      methodologyVersion: 'PERF-1',
      disclaimerCode: 'PAST_PERFORMANCE',
      unavailableReason: 'NO_NAV',
      endDate: null,
      categories: [],
    },
    freshness: {
      prices: marketOverview().data.freshness.prices,
      officialNavs: { newest: null, expected: '2026-12-23', upToDate: 0, late: 0, missing: 0 },
      portfolios: { newest: null, oldest: null, disclosed: 0, overdue: 0, missing: 0 },
    },
    ...change,
  });

/** The body of GET /api/v1/market/movers for one category. */
export const categoryMovers = (category: string) => {
  const inCategory = ({ categoryCode }: { categoryCode: string }) => categoryCode === category;
  const rises = marketEstimates.rises.filter(inCategory);
  const falls = marketEstimates.falls.filter(inCategory);
  return {
    data: {
      category,
      methodologyVersion: 'EQ-1',
      unavailableReason: null,
      basis: marketEstimates.basis,
      funds: rises.length + falls.length,
      day: marketEstimates.day.map(({ valuationAt }) => valuationAt),
      rises,
      falls,
    },
    meta: marketMeta,
  };
};

const inavMeta = { ...meta, disclaimerCode: 'INAV_STANDARD' };

/** Weekdays up to 24 December 2026, oldest first. Holidays do not matter for a fixture. */
function weekdays(number: number): string[] {
  const days: string[] = [];
  for (let day = new Date('2026-12-24T00:00:00Z'); days.length < number;) {
    if (day.getUTCDay() % 6 !== 0) days.unshift(day.toISOString().slice(0, 10));
    day = new Date(day.getTime() - 86_400_000);
  }
  return days;
}

/** Invented official changes and errors in percent, the same in every run. */
const accuracyDays = weekdays(64).map((date, index) => ({
  date,
  official: Math.sin(index * 1.7) * 0.8 + Math.cos(index * 0.6) * 0.35,
  error: Math.sin(index * 2.9) * 0.06 + (index % 13 === 5 ? 0.09 : 0.01),
}));

function errorSize(errors: readonly number[]) {
  const sizes = errors.map(Math.abs).sort((a, b) => a - b);
  const middle = sizes.length / 2;
  const median =
    sizes.length % 2 === 0 ? (sizes[middle - 1]! + sizes[middle]!) / 2 : sizes[Math.floor(middle)]!;
  return {
    medianPercent: median.toFixed(4),
    meanPercent: (sizes.reduce((sum, size) => sum + size, 0) / sizes.length).toFixed(4),
    percentile95Percent: sizes[Math.ceil(sizes.length * 0.95) - 1]!.toFixed(4),
    largestPercent: sizes.at(-1)!.toFixed(4),
  };
}

/** @param noChangeWins shows estimates that were worse than a forecast of no change */
function accuracySummary(days: typeof accuracyDays, funds = 1, excluded = 2, noChangeWins = false) {
  const errors = days.map(({ error }) => error);
  const noChange = days.map(({ official }) => (noChangeWins ? official / 1000 : -official));
  const closer = errors.filter((error, index) => Math.abs(error) < Math.abs(noChange[index]!));
  return {
    comparisons: days.length * funds,
    days: days.length,
    funds: days.length > 0 ? funds : 0,
    excluded,
    requiredDays: 20,
    statistics:
      days.length < 20
        ? null
        : {
            absoluteError: errorSize(errors),
            noChangeError: errorSize(noChange),
            averageSignedErrorPercent: (
              errors.reduce((sum, error) => sum + error, 0) / errors.length
            ).toFixed(4),
            closerThanNoChangePercent: ((closer.length / errors.length) * 100).toFixed(4),
            averageCoveragePercent: '97.4120',
            averagePortfolioAgeDays: '24.6',
          },
  };
}

const accuracyScope = (params: URLSearchParams) => ({
  estimateVersion: params.get('method') ?? 'EQ-1',
  accuracyVersion: 'ACC-1',
  estimateVersions: ['EQ-1'],
  basis: params.get('basis') ?? 'LAST_INTRADAY',
  period: params.get('period') ?? '3M',
  from: '2026-09-27',
  to: '2026-12-26',
});

const accuracyGroups = (days: typeof accuracyDays, funds = 1) => [
  { group: 'COVERAGE_COMPLETE', summary: accuracySummary(days.slice(0, -12), funds, 0) },
  { group: 'COVERAGE_PARTIAL', summary: accuracySummary(days.slice(-12), funds, 0) },
  { group: 'PORTFOLIO_UP_TO_15_DAYS', summary: accuracySummary([], funds, 0) },
  { group: 'PORTFOLIO_16_TO_30_DAYS', summary: accuracySummary(days.slice(0, 40), funds, 0) },
  { group: 'PORTFOLIO_OVER_30_DAYS', summary: accuracySummary(days.slice(40), funds, 0) },
];

interface AccuracyOptions {
  params?: URLSearchParams;
  /** Fewer than 20 days have no statistics. */
  dayCount?: number;
  noChangeWins?: boolean;
}

/** Invented results in the shape of GET /api/v1/estimation-accuracy. */
export function accuracyOverview({
  params = new URLSearchParams(),
  dayCount = 62,
  noChangeWins = false,
}: AccuracyOptions = {}) {
  const days = accuracyDays.slice(2, 2 + dayCount);
  return {
    data: {
      scope: accuracyScope(params),
      unavailableReason: null as string | null,
      summary: accuracySummary(days, 2, 5, noChangeWins),
      groups: accuracyGroups(days, 2),
      days: [
        ...accuracyDays.slice(0, 2).map(({ date }) => ({
          date,
          compared: 0,
          excluded: 2,
          medianAbsoluteErrorPercent: null,
          medianNoChangeErrorPercent: null,
        })),
        ...days.map(({ date, official, error }) => ({
          date,
          compared: 2,
          excluded: 0,
          medianAbsoluteErrorPercent: Math.abs(error).toFixed(4),
          medianNoChangeErrorPercent: Math.abs(official).toFixed(4),
        })),
      ],
      exclusions: [
        { reason: 'ESTIMATE_WITHHELD', count: 3 },
        { reason: 'NO_OFFICIAL_NAV', count: 2 },
      ],
      categories: [{ code: 'large-cap', name: 'Large Cap Fund' }],
    },
    meta: inavMeta,
  };
}

/** An answer that has only a reason. */
export function noAccuracy(reason: string) {
  const { data, meta: origin } = accuracyOverview({ dayCount: 0 });
  return {
    data: {
      ...data,
      unavailableReason: reason,
      summary: accuracySummary([], 0, 0),
      groups: [],
      days: [],
      exclusions: [],
      results: [],
    },
    meta: { ...origin, demo: false, sources: [] },
  };
}

export const fundAccuracies = () => ({
  data: [
    {
      schemeCode: 'DEMO-101',
      fundName: alphaFund.name,
      amcName: alphaFund.amc.name,
      summary: accuracySummary(accuracyDays.slice(2), 1, 2),
    },
    {
      schemeCode: 'DEMO-301',
      fundName: 'Demo Gamma Large Cap Fund',
      amcName: 'Demo Gamma Mutual Fund',
      summary: accuracySummary(accuracyDays.slice(-9), 1, 3),
    },
  ],
  page: { number: 0, size: 25, totalElements: 2 },
  meta: inavMeta,
});

/** Invented results in the shape of GET /api/v1/funds/{schemeCode}/estimation-accuracy. */
export function planAccuracy({
  params = new URLSearchParams(),
  dayCount = 62,
  noChangeWins = false,
}: AccuracyOptions = {}) {
  const days = accuracyDays.slice(2, 2 + dayCount);
  const baseNav = 31;
  const results = days.map(({ date, official, error }, index) => {
    const officialNav = baseNav * (1 + official / 100);
    const signedError = (officialNav * error) / 100;
    const indicativeNav = officialNav + signedError;
    return {
      date,
      exclusionReason: null as string | null,
      withheldReason: null as string | null,
      valuationAt: `${date}T09:59:00Z` as string | null,
      comparison: {
        indicativeNav: indicativeNav.toFixed(4),
        officialNav: officialNav.toFixed(4),
        baseNav: baseNav.toFixed(4),
        baseNavDate: accuracyDays[index + 1]!.date,
        estimatedChangePercent: ((indicativeNav / baseNav - 1) * 100).toFixed(4),
        officialChangePercent: official.toFixed(4),
        signedError: signedError.toFixed(4),
        absoluteError: Math.abs(signedError).toFixed(4),
        errorPercent: error.toFixed(4),
        noChangeErrorPercent: ((baseNav / officialNav - 1) * 100).toFixed(4),
        coveragePercent: '97.4120',
        weightBasis: 'UPDATED',
        portfolioDate: '2026-11-30',
        portfolioAgeDays: 24,
      },
    };
  });
  const [first, second] = accuracyDays;
  const leftOut = { valuationAt: null, withheldReason: null, comparison: null };
  return {
    data: {
      schemeCode: 'DEMO-101',
      scope: accuracyScope(params),
      unavailableReason: null as string | null,
      summary: accuracySummary(days, 1, 2, noChangeWins),
      groups: accuracyGroups(days),
      exclusions: [
        { reason: 'ESTIMATE_WITHHELD', count: 1 },
        { reason: 'NO_OFFICIAL_NAV', count: 1 },
      ],
      results: [
        ...results.toReversed(),
        { ...leftOut, date: second!.date, exclusionReason: 'NO_OFFICIAL_NAV' },
        {
          ...leftOut,
          date: first!.date,
          exclusionReason: 'ESTIMATE_WITHHELD',
          withheldReason: 'LOW_COVERAGE',
        },
      ],
    },
    meta: inavMeta,
  };
}

const codesIn = (params: URLSearchParams) => (params.get('schemeCodes') ?? '').split(',');

/** The body of every endpoint that the pages and the header read. */
export function demoBody(address: string): unknown {
  const { pathname, searchParams } = new URL(address, 'http://localhost');
  if (/\/funds\/[^/]+\/estimation-accuracy$/.test(pathname))
    return planAccuracy({ params: searchParams });
  if (pathname.endsWith('/estimation-accuracy')) return accuracyOverview({ params: searchParams });
  if (pathname.endsWith('/estimation-accuracy/funds')) return fundAccuracies();
  if (pathname.endsWith('/market/overview')) return marketOverview();
  if (pathname.endsWith('/market/movers'))
    return categoryMovers(searchParams.get('category') ?? '');
  if (pathname.endsWith('/funds')) return fundList([alphaFund, betaFund], 60);
  if (pathname.endsWith('/funds/indicative-nav'))
    return estimates(alphaEstimate, noEstimate('WITHHELD', 'LOW_COVERAGE'));
  if (pathname.endsWith('/indicative-nav')) return estimateDetail();
  if (pathname.endsWith('/indicative-nav/history')) return estimateDay;
  if (pathname.endsWith('/indicative-nav/contributions')) return contributions();
  if (pathname.endsWith('/funds/sectors')) return sectorComparison(codesIn(searchParams));
  if (pathname.endsWith('/sectors')) return fundSectors();
  if (pathname.endsWith('/funds/risk-metrics'))
    return comparedRisk(searchParams.get('period') ?? undefined);
  if (pathname.endsWith('/risk-metrics')) return fundRisk();
  if (pathname.endsWith('/risk-metrics/drawdown'))
    return falls(searchParams.get('period') ?? undefined);
  if (pathname.endsWith('/funds/compare')) return comparison(codesIn(searchParams));
  if (pathname.endsWith('/funds/overlap')) return overlap(codesIn(searchParams));
  if (pathname.endsWith('/funds/compare/growth')) return growth(codesIn(searchParams));
  if (pathname.endsWith('/funds/performance')) return comparedPerformance();
  if (pathname.endsWith('/performance')) return performance;
  if (pathname.endsWith('/performance/rolling')) return rollingReturns;
  if (pathname.endsWith('/performance/daily')) return dailyNavs;
  if (pathname.endsWith('/nav/series')) return navSeries;
  if (pathname.endsWith('/holdings')) return portfolio(searchParams.get('asOf') ?? undefined);
  if (pathname.endsWith('/holdings/changes')) {
    return changes(searchParams.get('from') ?? undefined, searchParams.get('to') ?? undefined);
  }
  if (pathname.endsWith('/holdings/history')) return disclosureHistory;
  if (pathname.endsWith('/amcs')) return amcList;
  if (pathname.endsWith('/fund-categories')) return categoryList;
  if (pathname.endsWith('/nav')) return latestNav();
  if (pathname.endsWith('/nav/history')) {
    const earlier = { ...alphaNav, value: '31.25', navDate: '2026-12-22', corrected: true };
    return navHistory([alphaNav, earlier], 60);
  }
  if (/\/funds\/[^/]+$/.test(pathname)) return { data: alphaFund, meta };
  return demoStatus;
}
