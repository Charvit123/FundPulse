import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ESTIMATE_DISCLAIMER } from '@/components/EstimateDisclaimer';
import {
  alphaEstimate,
  demoBody,
  estimateBasis,
  estimateDay,
  estimateDetail,
  estimates,
  fundList,
  noEstimate,
} from '@/test/fixtures';
import { jsonResponse, renderApp } from '@/test/render-app';
import { statusOf, toneOf } from './describe-estimate';
import { toChartPoints } from './estimate-chart';
import { parseEstimateDay, parseEstimateDetail } from './estimate-data';

vi.mock('@/components/chart/draw-chart', () => ({
  drawChart: () => ({ show: () => {}, remove: () => {} }),
}));

afterEach(() => vi.useRealTimers());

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

const TAB = '/funds/DEMO-101/estimate';
const DETAIL = '/DEMO-101/indicative-nav';
const table = (name: string) => screen.findByRole('table', { name });
const failure = () => new Response('{}', { status: 400 });

describe('estimate response', () => {
  const parse = (change: object) =>
    parseEstimateDetail(estimateDetail({ ...alphaEstimate, ...change }));

  it('keeps values as text', () => {
    const { estimate } = parse({});
    expect(estimate).toMatchObject({
      changePercent: '0.9815',
      rupees: { estimate: '31.5567', officialNav: '31.2500' },
    });
  });

  it('is refused when it could be misread', () => {
    expect(() => parse({ estimatedMovement: null })).toThrow();
    expect(() => parse({ basis: null })).toThrow();
    expect(() => parse({ status: 'WITHHELD', reason: null })).toThrow();
    expect(() => parse({ officialNav: null })).toThrow();
    expect(() => parse({ status: 'OFFICIAL' })).toThrow();
    const body = estimateDetail();
    body.data.holdings[0] = { ...body.data.holdings[0]!, contributionPercent: null };
    expect(() => parseEstimateDetail(body)).toThrow();
  });
});

describe('status of an estimate', () => {
  const read = (basis: object, status = 'COMPLETE') =>
    parseEstimateDetail(
      estimateDetail({ ...alphaEstimate, status, basis: { ...estimateBasis, ...basis } }),
    ).estimate;

  it('puts old prices before everything else', () => {
    const stale = read({ freshness: 'STALE' }, 'PARTIAL');
    expect([statusOf(stale), toneOf(stale)]).toEqual(['STALE', 'stale']);
    expect(statusOf(read({ sessionEnded: true }, 'PARTIAL'))).toBe('PARTIAL');
    expect(statusOf(read({ sessionEnded: true }))).toBeNull();
    expect(statusOf(read({}))).toBe('DELAYED');
  });
});

it('leaves a gap in the chart where an estimate is withheld or missing', () => {
  const { points } = parseEstimateDay(estimateDay);
  const later = { ...points.at(-1)!, valuationAt: '2026-12-24T09:10:00.000Z' };
  const shown = toChartPoints([...points, later]);
  expect(shown.map(({ value, afterGap }) => [value, afterGap])).toEqual([
    ['-0.1200', false],
    ['0.1500', false],
    ['0.4100', false],
    ['0.7000', true],
    ['0.8800', false],
    ['0.9815', false],
    ['0.9815', true],
  ]);
});

describe('estimate of one fund', () => {
  it('shows it as an estimate, with its basis and the disclaimer, apart from the official NAV', async () => {
    stubApi();
    renderApp(TAB);
    const heading = await screen.findByText('An estimate, not an official NAV');
    const card = heading.closest('section')!;
    expect(card).toHaveTextContent(/\+0\.98% est\./);
    expect(card).toHaveTextContent(/₹31\.56 est\..*official NAV of ₹31\.2500 for 23 Dec 2026/);
    expect(card).toHaveTextContent('Partial coverage');
    expect(card).toHaveTextContent('Demo data, not a real estimate');
    expect(card).toHaveTextContent(/Coverage91\.99?.*Portfolio disclosed for30 Nov 2026/);
    expect(card).toHaveTextContent(
      /14:11 IST to 14:20 IST, 24 Dec 2026\. The source is 15 minutes/,
    );
    expect(card).toHaveTextContent(/Calculated24 Dec 2026, 14:35 IST, with method EQ-1/);
    expect(card).toHaveTextContent(ESTIMATE_DISCLAIMER);

    const official = screen.getByRole('heading', { name: 'Official NAV' }).closest('section')!;
    expect(await within(official).findByText('₹31.4000')).toBeVisible();
    expect(official).not.toHaveTextContent('est.');
  });

  it('lists the largest contributions first, and the shares that could not be used', async () => {
    stubApi();
    renderApp(TAB);
    const used = within(await table('Shares behind the estimate')).getAllByRole('row');
    expect(used[1]).toHaveTextContent(
      /Demo Bank.*58\.70%.*₹510\.00.*14:20 IST.*\+2\.00%.*\+1\.17%/,
    );
    expect(used[2]).toHaveTextContent(/Demo Software.*-1\.00%.*-0\.27%/);
    const unused = await table('Shares without a usable price');
    expect(unused).toHaveTextContent(/Demo Steel.*6\.20%.*Price too old, or trading suspended/);
    expect(unused).toHaveTextContent(/Demo Tiny.*No valid ISIN disclosed.*Not available/);
    expect(screen.getByText(/Of the \+0\.98% estimated, \+0\.08% is assumed/)).toBeVisible();
  });

  it('offers the estimates of the day as a table, with the withheld one', async () => {
    const addresses = stubApi();
    renderApp(TAB);
    await userEvent.click(await screen.findByRole('button', { name: 'View as table' }));
    const day = await table('Estimates of the day');
    expect(within(day).getAllByRole('row')).toHaveLength(8);
    expect(within(day).getByRole('row', { name: /^14:05 IST/ })).toHaveTextContent('Withheld');
    expect(addresses().some((address) => address.endsWith('history?date=2026-12-24'))).toBe(true);
  });

  it('shows only the percentage without a NAV to start from', async () => {
    stubApi({
      [DETAIL]: () =>
        estimateDetail({
          ...alphaEstimate,
          officialNav: null,
          indicativeNav: null,
          indicativeNavUnavailableReason: 'NO_NAV_OF_PREVIOUS_DAY',
        }),
    });
    renderApp(TAB);
    expect(await screen.findByText('Percentage only')).toBeVisible();
    expect(screen.getByText(/official NAV of the previous trading day is not/)).toBeVisible();
    expect(screen.queryByText('₹31.56')).not.toBeInTheDocument();
  });

  it('gives the reason and no figure when the estimate is withheld', async () => {
    stubApi({ [DETAIL]: () => estimateDetail(noEstimate('WITHHELD', 'LOW_COVERAGE')) });
    renderApp(TAB);
    const reason = await screen.findByText('Estimate withheld: Too few usable prices');
    expect(reason.closest('section')).not.toHaveTextContent('est.');
    expect(reason.closest('section')).toHaveTextContent(ESTIMATE_DISCLAIMER);
  });

  it('says when a category has no estimate, and shows nothing else', async () => {
    stubApi({
      [DETAIL]: () => ({
        ...estimateDetail(),
        data: { estimate: noEstimate('UNAVAILABLE', 'CATEGORY_NOT_SUPPORTED'), holdings: [] },
      }),
    });
    renderApp(TAB);
    expect(await screen.findByText(/No indicative estimate for this category/)).toBeVisible();
    expect(screen.queryByText('Estimates of the day')).not.toBeInTheDocument();
  });

  it('warns about old prices', async () => {
    stubApi({
      [DETAIL]: () =>
        estimateDetail({ ...alphaEstimate, basis: { ...estimateBasis, freshness: 'STALE' } }),
    });
    renderApp(TAB);
    expect(await screen.findByText(/too old to say how the fund is moving now/)).toBeVisible();
  });

  it('offers to try again after a failure', async () => {
    let fails = true;
    stubApi({ [DETAIL]: () => (fails ? failure() : estimateDetail()) });
    renderApp(TAB);
    const retry = await screen.findByRole('button', { name: 'Try again' });
    fails = false;
    await userEvent.click(retry);
    expect(await screen.findByText('An estimate, not an official NAV')).toBeVisible();
  });
});

describe('tracker', () => {
  it('has a row for each fund, with the disclaimer above', async () => {
    const addresses = stubApi();
    renderApp('/inav');
    const rows = within(await table('Estimates by fund')).getAllByRole('row');
    expect(rows[1]).toHaveTextContent(
      /Demo Alpha.*₹31\.2500.*23 Dec 2026.*\+0\.98% est\..*₹31\.56 est\..*91\.99?.*30 Nov 2026.*Partial/,
    );
    expect(screen.getByText(ESTIMATE_DISCLAIMER)).toBeVisible();
    expect(screen.getByRole('status', { name: '' })).toBeInTheDocument();
    expect(addresses().find((address) => address.includes('/funds?'))).toMatch(
      /plan=DIRECT&option=GROWTH/,
    );
  });

  it('shows the reason instead of a figure for a withheld estimate', async () => {
    stubApi({
      '/funds/indicative-nav': () => estimates(noEstimate('WITHHELD', 'LOW_COVERAGE', 'DEMO-101')),
    });
    renderApp('/inav');
    const row = within(await table('Estimates by fund')).getAllByRole('row')[1]!;
    expect(row).toHaveTextContent(/Too few usable prices.*Withheld/);
    expect(row).not.toHaveTextContent('est.');
  });

  it('asks again every minute until it is paused', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime });
    const addresses = stubApi();
    const asked = () =>
      addresses().filter((address) => address.includes('/indicative-nav?')).length;
    renderApp('/inav');
    await table('Estimates by fund');
    expect(asked()).toBe(1);
    await vi.advanceTimersByTimeAsync(61_000);
    await waitFor(() => expect(asked()).toBe(2));
    await user.click(screen.getByRole('button', { name: 'Pause updates' }));
    await vi.advanceTimersByTimeAsync(180_000);
    expect(asked()).toBe(2);
  });

  it('says that there is no data yet', async () => {
    stubApi({ '/funds': () => fundList([]) });
    renderApp('/inav');
    expect(await screen.findByText('No fund data is available yet')).toBeVisible();
  });
});
