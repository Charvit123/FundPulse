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

/** The body of every endpoint that the explorer and the header read. */
export function demoBody(address: string): unknown {
  const { pathname } = new URL(address, 'http://localhost');
  if (pathname.endsWith('/funds')) return fundList([alphaFund, betaFund], 60);
  if (pathname.endsWith('/amcs')) return amcList;
  if (pathname.endsWith('/fund-categories')) return categoryList;
  return demoStatus;
}
