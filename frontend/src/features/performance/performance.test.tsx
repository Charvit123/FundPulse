import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import {
  alphaFund,
  betaFund,
  comparedPerformance,
  demoBody,
  fundList,
  noPerformance,
  performance,
  rollingReturns,
} from '@/test/fixtures';
import { jsonResponse, renderApp } from '@/test/render-app';
import { formatPercent } from '@/lib/format';
import { chartStart, monthsBefore } from './chart-period';
import { parsePerformance, parseRollingReturns } from './performance-data';

vi.mock('@/components/chart/draw-chart', () => ({
  drawChart: () => ({ show: () => {}, remove: () => {} }),
}));

/** Answers like the API, apart from the addresses that end as given. */
function stubApi(answers: Record<string, () => unknown> = {}) {
  const fetchMock = vi.fn<typeof fetch>((input) => {
    const address = input as string;
    const path = address.split('?')[0]!;
    const special = Object.entries(answers).find(([end]) => path.endsWith(end));
    const body = special ? special[1]() : demoBody(address);
    return Promise.resolve(body instanceof Response ? body : jsonResponse(body));
  });
  vi.stubGlobal('fetch', fetchMock);
  return () => fetchMock.mock.calls.map(([input]) => input as string);
}

const TAB = '/funds/DEMO-101/performance';
const table = (name: string) => screen.findByRole('table', { name });

describe('formatPercent', () => {
  it.each([
    ['4.1116', '+4.11%'],
    ['-0.5050', '-0.51%'],
    ['0.0000', '0.00%'],
    ['-0.0010', '0.00%'],
    // 1.005 is slightly less than 1.005 as a binary number, which would give 1.00.
    ['1.0050', '+1.01%'],
    ['123456.7000', '+1,23,456.70%'],
  ])('shows %s as %s', (text, shown) => {
    expect(formatPercent(text)).toBe(shown);
  });
});

describe('period of the chart', () => {
  it.each([
    ['2026-12-31', 1, '2026-11-30'],
    ['2026-05-31', 3, '2026-02-28'],
    ['2026-01-15', 1, '2025-12-15'],
    ['2028-02-29', 12, '2027-02-28'],
    ['2026-12-24', 120, '2016-12-24'],
  ])('goes from %s back %i months to %s, like the API', (day, months, start) => {
    expect(monthsBefore(day, months)).toBe(start);
  });

  it('has no start for the whole history', () => {
    expect(chartStart('max', '2026-12-24')).toBeUndefined();
  });
});

describe('performance response', () => {
  it('keeps percentages as text', () => {
    expect(parsePerformance(performance).periods[1]?.returnPercent).toBe('0.0000');
  });

  it('is refused when a return has no value or an unknown period', () => {
    const [first] = performance.data.periods;
    const body = (period: unknown) => ({
      ...performance,
      data: { ...performance.data, periods: [period] },
    });
    expect(() => parsePerformance(body({ ...first, returnPercent: null }))).toThrow();
    expect(() => parsePerformance(body({ ...first, returnPercent: 0.5 }))).toThrow();
    expect(() => parsePerformance(body({ ...first, period: '2Y' }))).toThrow();
    expect(() =>
      parseRollingReturns({
        ...rollingReturns,
        data: { ...rollingReturns.data, medianPercent: null },
      }),
    ).toThrow();
  });
});

describe('performance of one fund', () => {
  it('shows each return with its dates and NAVs, and why others are missing', async () => {
    stubApi();
    renderApp(TAB);
    const rows = within(await table('Returns by period'));
    const row = (name: string) => rows.getByRole('row', { name: new RegExp(`^${name}`) });
    expect(row('3 years')).toHaveTextContent(
      /\+20\.00%.*\+6\.25%.*22 Dec 2023.*₹20\.00.*24 Dec 2026.*₹24\.0000/,
    );
    expect(row('1 year')).toHaveTextContent(/\+12\.50%.*Only for over 1 year/);
    expect(row('3 months')).toHaveTextContent('No NAV near the start');
    expect(row('5 years')).toHaveTextContent('NAVs start on 22 Dec 2023');
    expect(screen.getByText(/Up to the latest NAV, 24 Dec 2026/)).toBeVisible();
  });

  it('states the benchmark, that it is not compared, and the past performance warning', async () => {
    stubApi();
    renderApp(TAB);
    expect(await screen.findByText(/stated benchmark is Demo 100 TRI/)).toHaveTextContent(
      'no licence for index data',
    );
    expect(screen.getByText(/Past performance may or may not be sustained/)).toBeVisible();
    expect(screen.queryByText(/^est\.$|is an estimate/)).not.toBeInTheDocument();
  });

  it('changes the period of the chart in the address and offers the values as a table', async () => {
    const addresses = stubApi();
    const router = renderApp(TAB);
    const slider = await screen.findByRole('slider', { name: /Official NAV over time/ });
    // One year back from 24 December 2026 leaves out June 2025.
    expect(slider).toHaveAttribute('aria-valuemax', '3');
    const periods = within(screen.getByRole('group', { name: 'Period of the chart' }));
    await userEvent.click(periods.getByRole('button', { name: '3Y' }));
    expect(router.state.location.search).toBe('?period=3Y');
    expect(slider).toHaveAttribute('aria-valuemax', '4');
    expect(screen.getByText(/NAVs start on 2 Jun 2025, so this is less/)).toBeVisible();

    await userEvent.click(screen.getByRole('button', { name: 'View as table' }));
    const daily = await table('Official NAV and daily change');
    expect(daily).toHaveTextContent(/₹24\.0000.*\+0\.50%.*since 22 Dec 2026.*First NAV/);
    expect(addresses().at(-1)).toMatch(/\/daily\?from=2023-12-24&page=0&size=25$/);
  });

  it('summarises rolling returns, and lists them newest first', async () => {
    const addresses = stubApi();
    renderApp(TAB);
    expect(await screen.findByText('Median')).toBeVisible();
    expect(screen.getByText('+7.50%')).toBeVisible();
    expect(screen.getByText(/2 more could not be calculated/)).toBeVisible();
    await userEvent.click(screen.getByRole('button', { name: 'View rolling returns as table' }));
    const rows = within(await table('Rolling returns')).getAllByRole('row');
    expect(rows[1]).toHaveTextContent(/24 Dec 2026.*23 Dec 2025.*\+20\.00%/);

    const windows = within(screen.getByRole('group', { name: 'Length of each period' }));
    await userEvent.click(windows.getByRole('button', { name: '3 years' }));
    await waitFor(() => expect(addresses().at(-1)).toMatch(/rolling\?window=3Y$/));
  });

  it('explains an IDCW option and leads to the Growth option', async () => {
    const addresses = stubApi({ '/performance': () => noPerformance('PAYOUT_DATA_MISSING') });
    const router = renderApp('/funds/DEMO-102/performance');
    expect(await screen.findByText('Returns are not shown for this option')).toBeVisible();
    expect(screen.queryByText('Rolling returns')).not.toBeInTheDocument();
    expect(addresses().some((address) => address.includes('rolling'))).toBe(false);
    await userEvent.click(screen.getByRole('link', { name: 'Open Direct, Growth Option' }));
    expect(router.state.location.pathname).toBe(TAB);
  });

  it.each([
    ['NO_NAV', 'No official NAV is available'],
    ['NOT_PERMITTED', 'Returns cannot be shown'],
  ])('explains %s', async (reason, title) => {
    stubApi({ '/performance': () => noPerformance(reason) });
    renderApp(TAB);
    expect(await screen.findByText(title)).toBeVisible();
  });

  it('warns about a large NAV change', async () => {
    const periods = performance.data.periods.map((period) => ({
      ...period,
      includesLargeNavChange: period.period === '1M',
    }));
    stubApi({ '/performance': () => ({ ...performance, data: { ...performance.data, periods } }) });
    renderApp(TAB);
    expect(await screen.findByText('A period has an unusually large NAV change')).toBeVisible();
    expect(screen.getAllByText('Large NAV change')).toHaveLength(1);
  });

  it('keeps the other panels when one fails', async () => {
    let works = false;
    stubApi({ '/performance': () => (works ? performance : jsonResponse({}, { status: 404 })) });
    renderApp(TAB);
    await screen.findByRole('alert');
    expect(await screen.findByText('Median')).toBeVisible();
    works = true;
    await userEvent.click(screen.getByRole('button', { name: 'Try again' }));
    expect(await table('Returns by period')).toBeVisible();
  });

  it('keeps the section when switching the plan, and can go back to the overview', async () => {
    stubApi();
    const router = renderApp(TAB);
    const plans = await screen.findByRole('navigation', { name: /Plans and options/ });
    await userEvent.click(within(plans).getByRole('link', { name: /Regular, Monthly IDCW/ }));
    expect(router.state.location.pathname).toBe('/funds/DEMO-102/performance');
    await userEvent.click(screen.getByRole('link', { name: 'Overview' }));
    await waitFor(() => expect(router.state.location.pathname).toBe('/funds/DEMO-102'));
  });
});

describe('performance across funds', () => {
  const lastFunds = (addresses: string[]) =>
    new URLSearchParams(
      addresses
        .filter((item) => /\/funds\?/.test(item))
        .at(-1)
        ?.split('?')[1],
    );

  it('starts with one category, Direct plans and Growth options', async () => {
    const directAlpha = { ...alphaFund, plans: alphaFund.plans.slice(0, 1) };
    const addresses = stubApi({ '/funds': () => fundList([directAlpha, betaFund]) });
    const router = renderApp('/performance');
    const rows = within(await table('Returns by fund'));
    expect(rows.getByRole('row', { name: /^Demo Alpha/ })).toHaveTextContent(
      /DEMO-101.*\+12\.50%.*from 24 Dec 2025.*\+6\.25%.*from 22 Dec 2023.*Not enough history/,
    );
    expect(rows.getByRole('row', { name: /^Demo Beta/ })).toHaveTextContent('Not available');
    expect(screen.getByText('Returns up to 24 Dec 2026')).toBeVisible();
    expect(screen.queryByText('These returns are not like for like')).not.toBeInTheDocument();
    expect(Object.fromEntries(lastFunds(addresses()))).toMatchObject({
      category: 'large-cap',
      plan: 'DIRECT',
      option: 'GROWTH',
    });

    await userEvent.selectOptions(screen.getByLabelText('Category'), 'All categories');
    expect(router.state.location.search).toBe('?category=all');
    await waitFor(() => expect(lastFunds(addresses()).has('category')).toBe(false));
  });

  it('says when the returns are not like for like', async () => {
    stubApi({
      '/funds/performance': () => comparedPerformance(['DIFFERENT_CATEGORIES', 'DIFFERENT_DATES']),
    });
    renderApp('/performance?category=all');
    const title = await screen.findByText('These returns are not like for like');
    expect(title.parentElement).toHaveTextContent(/different categories.*same days/);
  });

  it('says that there is no fund data', async () => {
    const addresses = stubApi({
      '/funds': () => fundList([]),
      '/fund-categories': () => ({ data: [], meta: {} }),
    });
    renderApp('/performance');
    expect(await screen.findByText('No fund data is available yet')).toBeVisible();
    expect(addresses().some((address) => address.includes('/funds/performance'))).toBe(false);
  });

  it('shows an error with a retry', async () => {
    let works = false;
    stubApi({
      '/funds/performance': () =>
        works ? comparedPerformance() : jsonResponse({}, { status: 404 }),
    });
    renderApp('/performance');
    await screen.findByRole('alert');
    works = true;
    await userEvent.click(screen.getByRole('button', { name: 'Try again' }));
    expect(await table('Returns by fund')).toBeVisible();
  });
});
