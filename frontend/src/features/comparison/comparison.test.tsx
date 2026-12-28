import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { comparison, demoBody, growth } from '@/test/fixtures';
import { jsonResponse, renderApp } from '@/test/render-app';
import { parseComparison, parseGrowth } from './comparison-data';
import { addFund, comparePath, readComparison, removeFund } from './comparison-search';
import { alignIndustries } from './industries';

vi.mock('@/components/chart/draw-lines', () => ({
  drawLines: () => ({ show: () => {}, remove: () => {} }),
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

const slotsIn = (schemes: string) => readComparison(new URLSearchParams({ schemes })).slots;
const THREE = '/compare?schemes=DEMO-1,DEMO-2,DEMO-3';
const figures = () => screen.findByRole('table', { name: 'Figures of each fund side by side' });

describe('the address of a comparison', () => {
  it('ignores repeated and invalid codes', () => {
    expect(slotsIn('demo-1, DEMO-2,DEMO-1,<b>,DEMO-3')).toEqual(['DEMO-1', 'DEMO-2', 'DEMO-3']);
  });

  it('keeps five and counts the others', () => {
    const search = readComparison(new URLSearchParams('schemes=A,B,C,D,E,F,G&period=5Y'));
    expect(search).toEqual({ slots: ['A', 'B', 'C', 'D', 'E'], tooMany: 2, period: '5Y' });
  });

  it('falls back for an unknown period', () => {
    expect(readComparison(new URLSearchParams('period=2D')).period).toBe('MAX');
  });

  it('keeps the place of the others when a fund is removed, and fills it again', () => {
    const removed = removeFund(['A', 'B', 'C'], 'B');
    expect(removed).toEqual(['A', null, 'C']);
    expect(comparePath(removed)).toBe('/compare?schemes=A,,C');
    expect(slotsIn('A,,C')).toEqual(removed);
    expect(addFund(removed, 'D')).toEqual(['A', 'D', 'C']);
    expect(removeFund(removed, 'C')).toEqual(['A']);
  });

  it('adds no fund twice and no sixth fund', () => {
    expect(addFund(['A', 'B'], 'A')).toEqual(['A', 'B']);
    expect(addFund(['A', 'B', 'C', 'D', 'E'], 'F')).toEqual(['A', 'B', 'C', 'D', 'E']);
  });
});

describe('comparison responses', () => {
  it('keep percentages as text and refuse a wrong one', () => {
    const body = comparison(['DEMO-1', 'DEMO-2']);
    expect(parseComparison(body).overlaps[0]?.percent).toBe('7.0000');
    body.data.overlaps[0]!.overlapPercent = 'about 7';
    expect(() => parseComparison(body)).toThrow('Expected a percentage');
  });

  it('give the reason instead of a portfolio', () => {
    const body = comparison(['DEMO-1']);
    const funds = [{ ...body.data.funds[0], portfolio: { unavailableReason: 'NOT_PERMITTED' } }];
    expect(parseComparison(comparison([], { funds })).funds[0]?.portfolio).toBe('NOT_PERMITTED');
  });

  it('keep the reason why a fund has no line', () => {
    expect(parseGrowth(growth(['A', 'B'])).lines[1]).toMatchObject({
      unavailable: 'PAYOUT_DATA_MISSING',
      points: [],
    });
  });
});

describe('industries of several funds', () => {
  it('joins equal names only, and does not fill a missing one with zero', () => {
    const rows = alignIndustries([
      [
        { name: 'Banks', weightPercent: '9.5000' },
        { name: 'IT', weightPercent: '12.0000' },
      ],
      [
        { name: ' BANKS', weightPercent: '10.0000' },
        { name: null, weightPercent: '1.0000' },
      ],
    ]);
    expect(rows.map(({ name, weights }) => [name, ...weights])).toEqual([
      ['IT', '12.0000', null],
      ['Banks', '9.5000', '10.0000'],
      [null, null, '1.0000'],
    ]);
  });
});

describe('Fund Comparison page', () => {
  it('starts with a search and compares after the second fund', async () => {
    const calls = stubApi();
    const user = userEvent.setup();
    const router = renderApp('/compare');
    expect(await screen.findByText('Add two funds to compare them')).toBeVisible();
    await user.type(screen.getByRole('searchbox', { name: /Find a fund/ }), 'demo{Enter}');
    await user.click(await screen.findByRole('button', { name: /Add Demo Alpha.*Direct/ }));
    expect(await screen.findByText('Add one more fund to compare')).toBeVisible();
    expect(screen.getByRole('button', { name: /Already added: Demo Alpha/ })).toBeDisabled();
    expect(calls().some((address) => address.includes('/funds/compare'))).toBe(false);

    await user.click(screen.getByRole('button', { name: /Add Demo Beta/ }));
    expect(await figures()).toBeVisible();
    expect(router.state.location.search).toBe('?schemes=DEMO-101,DEMO-201');
  });

  it('says that no fund data exists', async () => {
    stubApi({ '/amcs': () => ({ data: [], meta: { demo: false, sources: [] } }) });
    renderApp('/compare');
    expect(await screen.findByText('No fund data is available yet')).toBeVisible();
  });

  it('shows figures, the reason for missing ones, and the warnings', async () => {
    stubApi();
    renderApp(THREE);
    const table = within(await figures());
    const row = (name: string) => within(table.getByRole('row', { name: new RegExp(`^${name}`) }));
    expect(row('3 years, per year').getAllByText('+6.25%')).toHaveLength(2);
    expect(row('3 years, per year').getByText('No payout data for this option')).toBeVisible();
    expect(row('5 years, per year').getAllByText('NAV history too short')).toHaveLength(2);
    expect(row('Category').getByText('Not stated')).toBeVisible();
    expect(screen.getByText(/Direct and Regular plans are mixed/)).toBeVisible();
    expect(screen.getByText(/could not be checked/)).toBeVisible();
    expect(screen.getByText(/Fund size \(AUM\) and expense ratios/)).toBeVisible();
    // In the page title. The market status strip marks only the prices.
    expect(screen.getAllByText('Demo data, not real funds')).toHaveLength(1);
    expect(screen.queryByText(/best/i)).not.toBeInTheDocument();
  });

  it('shows the two risk figures of official NAVs, or why there are none', async () => {
    stubApi();
    renderApp(THREE);
    const table = await screen.findByRole('table', { name: 'Figures of each fund side by side' });
    const cells = (name: string) =>
      within(within(table).getByRole('rowheader', { name }).closest('tr') as HTMLElement)
        .getAllByRole('cell')
        .map((cell) => cell.lastElementChild?.textContent);
    expect(cells('Standard deviation, 3 years').slice(0, 2)).toEqual([
      '13.41%per year',
      'No payout data for this option',
    ]);
    expect(cells('Maximum drawdown, 1 year')[0]).toBe('-6.40%');
    expect(cells('Maximum drawdown, 5 years')[0]).toBe('NAV history too short');
    expect(screen.getByText(/no source for a risk-free rate is approved/)).toBeVisible();
  });

  it('joins industries by name and says when the names can differ', async () => {
    stubApi();
    renderApp(THREE);
    const table = await screen.findByRole('table', { name: 'Weight of each industry by fund' });
    expect(within(table).getAllByRole('row')).toHaveLength(4);
    expect(within(table).getAllByText('Not listed')).toHaveLength(3);
    expect(screen.getByText(/does not mean zero/)).toBeVisible();
  });

  it('shows the pairs with the largest overlap first and the shares of the chosen one', async () => {
    stubApi();
    const user = userEvent.setup();
    renderApp(THREE);
    const list = await screen.findByRole('list', { name: 'Pairs of funds' });
    const pairs = within(list).getAllByRole('button');
    expect(pairs.map((pair) => pair.textContent)).toEqual([
      expect.stringMatching(/Beta.*Fund 317\.00%$/),
      expect.stringMatching(/Alpha.*Fund 38\.00%$/),
      expect.stringMatching(/Alpha.*Beta.*7\.00%$/),
    ]);
    expect(pairs[0]).toHaveAttribute('aria-pressed', 'true');
    await user.click(pairs[2]!);
    expect(pairs[2]).toHaveAttribute('aria-pressed', 'true');
    const shares = screen.getByRole('table', { name: 'Shares that both funds hold' });
    expect(within(shares).getByRole('columnheader', { name: /Beta/ })).toBeVisible();
  });

  it('has the chart as a table, with a gap where a fund has no NAV', async () => {
    stubApi();
    const user = userEvent.setup();
    renderApp(THREE);
    const chart = await screen.findByRole('slider', { name: /Growth of 100/ });
    expect(chart).toHaveAttribute('aria-valuetext', expect.stringContaining('24 Dec 2026'));
    chart.focus();
    await user.keyboard('{ArrowLeft}');
    expect(chart).toHaveAttribute('aria-valuetext', expect.stringContaining('No NAV that day'));
    await user.click(screen.getByRole('button', { name: 'View as table' }));
    const table = screen.getByRole('table', { name: 'Growth of 100 by day' });
    expect(within(table).getByRole('row', { name: /22 Dec 2026.*100\.50.*No NAV/ })).toBeVisible();
    expect(screen.getByText(/is not in the chart/)).toHaveTextContent('No payout data');
  });

  it('asks for another period and keeps it in the address', async () => {
    const calls = stubApi();
    const user = userEvent.setup();
    const router = renderApp(THREE);
    await user.click(await screen.findByRole('button', { name: '3Y' }));
    expect(router.state.location.search).toBe('?schemes=DEMO-1,DEMO-2,DEMO-3&period=3Y');
    await waitFor(() => expect(calls().at(-1)).toContain('period=3Y'));
  });

  it('removes a fund without moving the others', async () => {
    stubApi();
    const user = userEvent.setup();
    const router = renderApp(THREE);
    await user.click(
      await screen.findByRole('button', { name: 'Remove Demo Beta Flexi Cap Fund' }),
    );
    expect(router.state.location.search).toBe('?schemes=DEMO-1,,DEMO-3');
  });

  it('does not offer a sixth fund and says when the link has more', async () => {
    const calls = stubApi();
    renderApp('/compare?schemes=A,B,C,D,E,F');
    await figures();
    expect(screen.getByText(/Remove one to add another/)).toBeVisible();
    expect(screen.queryByRole('button', { name: 'Add a fund' })).not.toBeInTheDocument();
    expect(screen.getByText('Only the first 5 funds of this link are shown')).toBeVisible();
    expect(calls().find((address) => address.includes('/funds/compare?'))).toContain(
      'schemeCodes=A%2CB%2CC%2CD%2CE',
    );
  });

  it('names an unknown code and compares the others', async () => {
    stubApi({
      '/funds/compare': () => comparison(['DEMO-1', 'DEMO-2'], { unknownSchemeCodes: ['DEMO-3'] }),
    });
    renderApp(THREE);
    expect(
      await screen.findByText('No fund with the scheme code DEMO-3 is available'),
    ).toBeVisible();
    expect(await figures()).toBeVisible();
  });

  it('explains when no code is known, and other errors can be tried again', async () => {
    let status = 404;
    stubApi({
      '/funds/compare': () => new Response('{}', { status }),
    });
    const user = userEvent.setup();
    const router = renderApp(THREE);
    expect(await screen.findByText('None of these funds is available')).toBeVisible();
    status = 400;
    await router.navigate('/compare?schemes=DEMO-4,DEMO-5');
    await user.click(await screen.findByRole('button', { name: 'Try again' }));
    expect(await screen.findByRole('alert')).toBeVisible();
  });
});
