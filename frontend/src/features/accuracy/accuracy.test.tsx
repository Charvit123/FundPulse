import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import {
  accuracyOverview,
  demoBody,
  fundAccuracies,
  noAccuracy,
  planAccuracy,
} from '@/test/fixtures';
import { jsonResponse, renderApp } from '@/test/render-app';
import { parseFundAccuracies, parseOverview, parsePlanAccuracy } from './accuracy-data';
import { headlineOf, noChangeWins, whyLeftOut } from './describe-accuracy';

vi.mock('@/components/chart/draw-lines', () => ({
  drawLines: () => ({ show: vi.fn(), remove: vi.fn() }),
}));

/** @param answers by the end of the path, instead of the usual ones */
function stubApi(answers: Record<string, unknown> = {}) {
  const fetchMock = vi.fn<typeof fetch>((input) => {
    const address = input as string;
    const end = Object.keys(answers).find((path) => address.split('?')[0]!.endsWith(path));
    const body = end ? answers[end] : demoBody(address);
    return Promise.resolve(body instanceof Response ? body : jsonResponse(body));
  });
  vi.stubGlobal('fetch', fetchMock);
  return () => fetchMock.mock.calls.map(([input]) => input as string);
}

const ALL = '/api/v1/estimation-accuracy';
const FUND = '/funds/DEMO-101/estimation-accuracy';
const tiles = async () =>
  within(await screen.findByRole('list', { name: 'Accuracy figures' })).getAllByRole('listitem');
const title = () => screen.getByRole('heading', { level: 1 });

describe('accuracy responses', () => {
  it('are refused when statistics rest on too few days', () => {
    const body = accuracyOverview();
    body.data.summary.days = 19;
    expect(() => parseOverview(body)).toThrow('Statistics from too few days');
  });

  it('are refused without a comparison or a reason, and with both', () => {
    const neither = planAccuracy();
    neither.data.results[0]!.comparison = null;
    expect(() => parsePlanAccuracy(neither)).toThrow('Expected a comparison or a reason');
    const both = planAccuracy();
    both.data.results[0]!.exclusionReason = 'NO_BASE_NAV';
    expect(() => parsePlanAccuracy(both)).toThrow('Expected a comparison or a reason');
  });

  it('are refused with an unknown reason', () => {
    const body = accuracyOverview();
    body.data.exclusions[0]!.reason = 'ERROR_TOO_LARGE';
    expect(() => parseOverview(body)).toThrow('Expected one of');
  });

  it('leave days without any comparison out of the chart', () => {
    const body = accuracyOverview();
    expect(body.data.days).toHaveLength(64);
    expect(parseOverview(body).days).toHaveLength(62);
  });
});

describe('words for accuracy', () => {
  it('state a typical error only with enough days', () => {
    const { funds } = parseFundAccuracies(fundAccuracies());
    expect(headlineOf(funds[0]!.summary, true)).toMatch(
      /^On half of the days, the estimate was within 0\.\d\d%$/,
    );
    expect(headlineOf(funds[1]!.summary, true)).toBe('Not enough days yet');
    expect(headlineOf({ ...funds[1]!.summary, comparisons: 0 }, true)).toBeUndefined();
  });

  it('count a tie as a win for no change', () => {
    const { summary } = parseOverview(accuracyOverview());
    expect(noChangeWins(summary)).toBe(false);
    const statistics = { ...summary.statistics!, noChange: summary.statistics!.error };
    expect(noChangeWins({ ...summary, statistics })).toBe(true);
  });

  it('name the reason behind a withheld estimate', () => {
    const { results } = parsePlanAccuracy(planAccuracy());
    expect(whyLeftOut(results[0]!)).toBeNull();
    expect(whyLeftOut(results.at(-1)!)).toBe('Estimate withheld: too few usable prices');
  });
});

describe('accuracy of all funds', () => {
  it('shows the error beside the simplest guess and says that the data is invented', async () => {
    stubApi();
    renderApp('/accuracy');
    const [median, percentile, noChange, excluded] = await tiles();
    const { error, noChange: guess } = parseOverview(accuracyOverview()).summary.statistics!;
    const shown = (value: string) => `${Number(value).toFixed(2)}%`;
    expect(median).toHaveTextContent(`Median error${shown(error.median)}`);
    expect(percentile).toHaveTextContent(shown(error.percentile95));
    expect(noChange).toHaveTextContent(shown(guess.median));
    expect(excluded).toHaveTextContent('Comparisons left out5');
    expect(title()).toHaveTextContent(
      `In half of all comparisons, the estimate was within ${shown(error.median)}`,
    );
    expect(document.title).toBe('iNAV Accuracy | FundPulse');
    expect(screen.getByText(/124 comparisons of 2 funds on 62 trading days/)).toBeVisible();
    expect(screen.getByText(/invented and say nothing about real accuracy/)).toBeVisible();
    expect(screen.getByText(/Estimate method EQ-1, comparison method ACC-1/)).toBeVisible();
    expect(screen.getByText(/^Indicative NAV is an estimate, not the official NAV/)).toBeVisible();
    expect(screen.getByText('Estimate withheld: 3 comparisons')).toBeVisible();
    expect(screen.queryByText(/no better than saying/)).not.toBeInTheDocument();
  });

  it('gives no error with too few days, in the page and in the tables', async () => {
    stubApi({ [ALL]: accuracyOverview({ dayCount: 19 }) });
    renderApp('/accuracy');
    expect(await screen.findByText('19 trading days of the 20 needed')).toBeVisible();
    expect(title()).toHaveTextContent('Not enough days yet');
    expect(screen.queryByRole('list', { name: 'Accuracy figures' })).not.toBeInTheDocument();
    const table = await screen.findByRole('table', { name: 'Accuracy by fund' });
    const row = within(table).getByRole('row', { name: /Demo Gamma/ });
    expect(within(row).getAllByText('Needs 20 days')).toHaveLength(4);
  });

  it('says so when no change was the better forecast', async () => {
    stubApi({ [ALL]: accuracyOverview({ noChangeWins: true }) });
    renderApp('/accuracy');
    expect(await screen.findByText(/no better than saying “no change”/)).toBeVisible();
  });

  it('keeps the filters in the address and sends them', async () => {
    const calls = stubApi();
    const router = renderApp('/accuracy?page=2');
    await tiles();
    await userEvent.click(screen.getByRole('button', { name: '6 months' }));
    await userEvent.click(screen.getByRole('button', { name: 'With official closing prices' }));
    await userEvent.selectOptions(screen.getByLabelText('Category'), 'Large Cap Fund');
    expect(router.state.location.search).toBe('?period=6M&basis=OFFICIAL_CLOSE&category=large-cap');
    await waitFor(() =>
      expect(calls()).toContain(`${ALL}?period=6M&basis=OFFICIAL_CLOSE&category=large-cap`),
    );
    expect(screen.getByText(/Readers never saw these estimates/)).toBeVisible();
    expect(screen.queryByLabelText('Method version')).not.toBeInTheDocument();
  });

  it('lets the reader choose a method version when there are several', async () => {
    const body = accuracyOverview();
    body.data.scope.estimateVersions = ['EQ-2', 'EQ-1'];
    const calls = stubApi({ [ALL]: body });
    renderApp('/accuracy');
    await userEvent.selectOptions(await screen.findByLabelText('Method version'), 'EQ-2');
    await waitFor(() =>
      expect(calls()).toContain(`${ALL}?period=3M&basis=LAST_INTRADAY&method=EQ-2`),
    );
  });

  it('shows the same days as a table', async () => {
    stubApi();
    renderApp('/accuracy');
    await userEvent.click(await screen.findByRole('button', { name: 'View as table' }));
    const table = screen.getByRole('table', { name: 'Error on each day' });
    expect(within(table).getAllByRole('row')).toHaveLength(26);
    expect(within(table).getByRole('rowheader', { name: '24 Dec 2026' })).toBeVisible();
  });

  it.each([
    ['NOT_RELEASED', 'The accuracy is still being checked'],
    ['NO_RESULTS', 'Nothing has been compared yet'],
  ])('explains %s and shows no figures', async (reason, words) => {
    stubApi({ [ALL]: noAccuracy(reason) });
    renderApp('/accuracy');
    expect(await screen.findByText(words)).toBeVisible();
    expect(title()).toHaveTextContent('iNAV Accuracy');
    expect(screen.queryByRole('table')).not.toBeInTheDocument();
    expect(screen.getByText('What is compared, and what that cannot show')).toBeVisible();
  });

  it('offers to try again after an error', async () => {
    stubApi({ [ALL]: jsonResponse({}, { status: 400 }) });
    renderApp('/accuracy');
    expect(await screen.findByRole('button', { name: 'Try again' })).toBeVisible();
  });
});

describe('accuracy of one fund', () => {
  it('opens from the list and shows every day with both values', async () => {
    stubApi();
    const router = renderApp('/accuracy?period=6M');
    await userEvent.click(await screen.findByRole('link', { name: 'Demo Alpha Large Cap Fund' }));
    const table = await screen.findByRole('table', { name: 'Estimate and official NAV by day' });
    expect(router.state.location.search).toBe('?period=6M&scheme=DEMO-101');
    expect(title()).toHaveTextContent(/^On half of the days/);
    const { comparison } = planAccuracy().data.results[0]!;
    const row = within(table).getByRole('row', { name: /24 Dec 2026/ });
    expect(row).toHaveTextContent('Prices to 15:29 IST');
    expect(row).toHaveTextContent(`₹${comparison!.officialNav}`);
    expect(screen.getByRole('img', { name: /^62 days as dots/ })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'All funds' })).toHaveAttribute(
      'href',
      '/accuracy?period=6M',
    );
  });

  it('lists days that were left out with their reason and without a number', async () => {
    stubApi();
    renderApp('/accuracy?scheme=DEMO-101');
    await screen.findByRole('table', { name: 'Estimate and official NAV by day' });
    const pages = screen.getAllByRole('navigation', { name: 'Pages of the list' }).at(-1)!;
    await userEvent.selectOptions(within(pages).getByLabelText('Rows per page'), '100');
    const row = screen.getByRole('row', { name: /too few usable prices/ });
    expect(within(row).getAllByText('Left out')).toHaveLength(6);
    expect(row).not.toHaveTextContent('₹');
  });

  it('explains why an option has no comparison', async () => {
    stubApi({ [FUND]: noAccuracy('PAYOUT_DATA_MISSING') });
    renderApp('/accuracy?scheme=DEMO-101');
    expect(await screen.findByText('IDCW options are not compared')).toBeVisible();
    expect(screen.getByRole('link', { name: 'All funds' })).toBeVisible();
  });

  it('is linked from the estimate of the fund', async () => {
    stubApi();
    renderApp('/funds/DEMO-101/estimate');
    expect(
      await screen.findByRole('link', { name: 'past estimates and official NAVs' }),
    ).toHaveAttribute('href', '/accuracy?scheme=DEMO-101');
  });
});
