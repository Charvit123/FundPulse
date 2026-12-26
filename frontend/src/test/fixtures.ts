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
      fields: ['OFFICIAL_NAV', 'RETURNS', 'PORTFOLIO', 'OVERLAP'],
      returnsMethodologyVersion: 'PERF-1',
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
        { field: 'RISK_METRICS', reason: 'NOT_BUILT' },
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

const codesIn = (params: URLSearchParams) => (params.get('schemeCodes') ?? '').split(',');

/** The body of every endpoint that the pages and the header read. */
export function demoBody(address: string): unknown {
  const { pathname, searchParams } = new URL(address, 'http://localhost');
  if (pathname.endsWith('/funds')) return fundList([alphaFund, betaFund], 60);
  if (pathname.endsWith('/funds/indicative-nav'))
    return estimates(alphaEstimate, noEstimate('WITHHELD', 'LOW_COVERAGE'));
  if (pathname.endsWith('/indicative-nav')) return estimateDetail();
  if (pathname.endsWith('/indicative-nav/history')) return estimateDay;
  if (pathname.endsWith('/indicative-nav/contributions')) return contributions();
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
