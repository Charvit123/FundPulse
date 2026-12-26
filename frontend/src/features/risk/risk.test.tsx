import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { comparedRisk, demoBody, falls, fundRisk } from '@/test/fixtures';
import { jsonResponse, renderApp } from '@/test/render-app';
import { formatMetric, hiddenMetrics } from './describe-risk';
import { parseFalls, parseFundRisk } from './risk-data';

vi.mock('@/components/chart/draw-chart', () => ({
  drawChart: () => ({ show: vi.fn(), remove: vi.fn() }),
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

const FUND = '/funds/DEMO-101/risk';
const figures = () => screen.findByRole('list', { name: 'Risk figures' });
const table = () => screen.findByRole('table', { name: 'Risk figures by fund' });
const headers = async () =>
  within(await table())
    .getAllByRole('columnheader')
    .map((header) => header.textContent);

describe('risk responses', () => {
  it('are refused without a value or a reason, and with another frequency', () => {
    const empty = fundRisk();
    empty.data.plan.periods[0]!.metrics[0]!.value = null;
    expect(() => parseFundRisk(empty)).toThrow('Expected text');
    const monthly = fundRisk();
    monthly.data.assumptions.returnFrequency = 'MONTHLY';
    expect(() => parseFundRisk(monthly)).toThrow('Expected weekly returns');
    const wrong = falls();
    wrong.data.falls[0]!.percent = '3%';
    expect(() => parseFalls(wrong)).toThrow('Expected a percentage');
  });
});

describe('words for risk figures', () => {
  it('give each metric its own unit', () => {
    expect(formatMetric('STANDARD_DEVIATION', '13.4127')).toBe('13.41%');
    expect(formatMetric('MAXIMUM_DRAWDOWN', '-14.2718')).toBe('-14.27%');
    expect(formatMetric('ALPHA', '-0.8514')).toBe('-0.85 points');
    expect(formatMetric('BETA', '0.9421')).toBe('0.94');
  });

  it('join metrics that are missing for the same reason', () => {
    const { plan } = parseFundRisk(fundRisk());
    const dates = { startDate: '2021-12-24', firstNavDate: '2023-12-01' };
    expect(hiddenMetrics(plan.periods[1]!.metrics, dates)).toEqual([
      expect.stringMatching(/^Sharpe ratio and Sortino ratio: a risk-free rate is needed/),
      expect.stringMatching(/^Alpha, beta and tracking error: the total return index/),
    ]);
    expect(hiddenMetrics(plan.periods[2]!.metrics, dates)).toEqual([
      expect.stringMatching(/needs NAVs from 24 Dec 2021, and they start on 1 Dec 2023\.$/),
    ]);
  });
});

describe('risk of a fund', () => {
  it('shows only figures that can be worked out, with their basis', async () => {
    stubApi();
    renderApp(FUND);
    const tiles = within(await figures()).getAllByRole('listitem');
    expect(tiles).toHaveLength(2);
    expect(tiles[0]).toHaveTextContent('Standard deviation13.41% per year');
    expect(tiles[0]).toHaveTextContent('From 154 of 156 weekly returns');
    expect(tiles[1]).toHaveTextContent('Maximum drawdown-14.27% in the whole period');
    expect(tiles[1]).toHaveTextContent('From every NAV, 738 in total');
    expect(screen.getByText(/between 22 Dec 2023 and 18 Dec 2026/)).toBeVisible();
    expect(screen.getByText(/no licence for index data/)).toBeVisible();
    expect(screen.getByText(/None is in use, because no source has been approved/)).toBeVisible();
    expect(screen.getByText(/not a rating or a recommendation/)).toBeVisible();
    expect(
      await screen.findByText(
        /-14\.27%, from 26 Sept? 2024 to 4 Mar 2025\. It was not back at that peak/,
      ),
    ).toBeVisible();
  });

  it('changes the period in the address and says when the history is too short', async () => {
    const calls = stubApi();
    const router = renderApp(FUND);
    await figures();
    await userEvent.click(screen.getByRole('button', { name: '1 year' }));
    expect(router.state.location.search).toBe('?period=1Y');
    expect(await screen.findByText('From 50 of 52 weekly returns')).toBeVisible();
    await waitFor(() =>
      expect(calls().some((address) => address.endsWith('/drawdown?period=1Y'))).toBe(true),
    );
    await userEvent.click(screen.getByRole('button', { name: '5 years' }));
    expect(screen.queryByRole('list', { name: 'Risk figures' })).not.toBeInTheDocument();
    expect(screen.getByText(/needs NAVs from 24 Dec 2021/)).toBeVisible();
    await waitFor(() =>
      expect(screen.queryByText('Fall from the previous peak')).not.toBeInTheDocument(),
    );
  });

  it('shows the other metrics once a benchmark and a rate are approved', async () => {
    stubApi({ '/DEMO-101/risk-metrics': fundRisk(true) });
    renderApp(FUND);
    const list = await figures();
    expect(within(list).getAllByRole('listitem')).toHaveLength(7);
    expect(list).toHaveTextContent('Alpha-0.85 points');
    expect(screen.getByText('Demo bill, 91 days, the same for every fund.')).toBeVisible();
    await userEvent.click(screen.getByRole('button', { name: '1 year' }));
    expect(within(await figures()).getAllByRole('listitem')).toHaveLength(4);
    expect(screen.getByText(/mostly chance over less than 3 years/)).toBeVisible();
  });

  it('gives every fall in a table', async () => {
    stubApi();
    renderApp(FUND);
    await userEvent.click(await screen.findByRole('button', { name: 'View as table' }));
    const list = screen.getByRole('table', { name: 'Fall from the previous peak by day' });
    expect(within(list).getAllByRole('rowheader')[0]).toHaveTextContent('18 Dec 2026');
    await userEvent.click(screen.getByRole('button', { name: 'Next' }));
    expect(screen.getByText('Page 2 of 32')).toBeVisible();
  });

  it('starts with one year when the NAVs do not go back three', async () => {
    const answer = fundRisk();
    answer.data.plan.periods[1] = { ...answer.data.plan.periods[2]!, period: '3Y' };
    stubApi({ '/DEMO-101/risk-metrics': answer });
    renderApp(FUND);
    await figures();
    expect(screen.getByRole('button', { name: '1 year' })).toHaveAttribute('aria-pressed', 'true');
  });

  it('has none for an IDCW option and links to the Growth option', async () => {
    const reason = { unavailableReason: 'PAYOUT_DATA_MISSING', periods: [] };
    stubApi({ '/DEMO-102/risk-metrics': fundRisk(false, reason) });
    renderApp('/funds/DEMO-102/risk');
    expect(await screen.findByText('Risk figures are not available for this plan')).toBeVisible();
    expect(screen.getByRole('link', { name: 'Open Direct, Growth Option' })).toHaveAttribute(
      'href',
      '/funds/DEMO-101/risk',
    );
  });

  it('marks a large change of the NAV', async () => {
    const answer = fundRisk();
    answer.data.plan.periods[1]!.includesLargeNavChange = true;
    stubApi({ '/DEMO-101/risk-metrics': answer });
    renderApp(FUND);
    expect(await screen.findByText(/Includes a NAV more than 20% away/)).toBeVisible();
  });
});

describe('Risk & Analytics page', () => {
  it('shows one category and period, without columns that nobody has', async () => {
    const calls = stubApi();
    renderApp('/risk');
    expect(await headers()).toEqual(['Fund', 'Standard deviation', 'Maximum drawdown']);
    expect(calls().some((address) => address.includes('category=large-cap'))).toBe(true);
    expect(calls().some((address) => /risk-metrics\?.*period=3Y/.test(address))).toBe(true);
    expect(screen.getByRole('status')).toHaveTextContent('Weeks from 22 Dec 2023 to 18 Dec 2026');
    expect(screen.getByText(/No fund here has a figure for Sharpe ratio/)).toHaveTextContent(
      'Reasons: no risk-free rate, no benchmark data.',
    );
    // Two of the three plans in the list have no NAV.
    expect(within(await table()).getAllByText('No official NAV')).toHaveLength(4);
    expect(screen.getByText(/Sorted by name, not by risk/)).toBeVisible();
  });

  it('warns about figures that are not like for like', async () => {
    stubApi({
      '/funds/risk-metrics': comparedRisk('3Y', true, [
        'DIFFERENT_CATEGORIES',
        'DIFFERENT_BENCHMARKS',
      ]),
    });
    renderApp('/risk?category=all');
    expect(await headers()).toHaveLength(8);
    expect(screen.getByText(/which does not make it a better one/)).toBeVisible();
    expect(screen.getByText(/measured against different benchmarks/)).toBeVisible();
  });

  it('keeps the period in the address', async () => {
    stubApi();
    const router = renderApp('/risk');
    await table();
    await userEvent.click(screen.getByRole('button', { name: '1 year' }));
    expect(router.state.location.search).toBe('?period=1Y');
    expect(await screen.findByText('11.08%')).toBeVisible();
  });

  it('offers to try again after an error', async () => {
    stubApi({ '/funds/risk-metrics': new Response('', { status: 400 }) });
    renderApp('/risk');
    expect(await screen.findByRole('button', { name: 'Try again' })).toBeVisible();
  });
});
