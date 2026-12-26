import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { demoBody, overlap } from '@/test/fixtures';
import { jsonResponse, renderApp } from '@/test/render-app';
import { addPercents } from '@/lib/add-percents';
import { bandsOf } from './bands';
import { parseOverlap } from './overlap-data';

/** @param answer instead of the overlap of the funds in the address */
function stubApi(answer?: () => unknown) {
  const fetchMock = vi.fn<typeof fetch>((input) => {
    const address = input as string;
    const isOverlap = address.split('?')[0]!.endsWith('/funds/overlap');
    const body = isOverlap && answer ? answer() : demoBody(address);
    return Promise.resolve(body instanceof Response ? body : jsonResponse(body));
  });
  vi.stubGlobal('fetch', fetchMock);
  return () => fetchMock.mock.calls.map(([input]) => input as string);
}

const TWO = '/overlap?schemes=DEMO-1,DEMO-2';
const THREE = '/overlap?schemes=DEMO-1,DEMO-2,DEMO-3';
const heatmap = () => screen.findByRole('table', { name: 'Weight of each shared stock by fund' });
const chart = () => screen.findByRole('figure', { name: /Weight of each shared stock in both/ });

describe('overlap response', () => {
  it('tells a share that is not held from one without a known weight', () => {
    const { sharedStocks, funds } = parseOverlap(overlap(['DEMO-1', 'DEMO-2']));
    expect(funds.map(({ schemeCode }) => schemeCode)).toEqual(['DEMO-1', 'DEMO-2']);
    const tiny = sharedStocks.find(({ name }) => name === 'Demo Tiny Limited')!;
    expect(tiny.weights.get('DEMO-1')).toBe('0.4000');
    expect(tiny.weights.get('DEMO-2')).toBeNull();
    const pharma = parseOverlap(overlap(['DEMO-1', 'DEMO-2', 'DEMO-3'])).sharedStocks.find(
      ({ name }) => name === 'Demo Pharma Limited',
    )!;
    expect(pharma.weights.has('DEMO-2')).toBe(false);
  });

  it('is refused with a wrong percentage or a missing fund in the matrix', () => {
    const wrong = overlap(['DEMO-1', 'DEMO-2']);
    wrong.data.pairs[0]!.overlapPercent = 'about 20';
    expect(() => parseOverlap(wrong)).toThrow('Expected a percentage');
    const short = overlap(['DEMO-1', 'DEMO-2']);
    short.data.sharedStocks[0]!.holdings.pop();
    expect(() => parseOverlap(short)).toThrow('Expected one holding for each fund');
  });
});

describe('bands of the shared stocks', () => {
  const stock = (key: number, first: string, second: string) => ({
    key: String(key),
    name: `Demo ${key}`,
    firstPercent: first,
    secondPercent: second,
    sharedPercent: first,
  });

  it('are as thick as the weights, on one scale', () => {
    const [large, small] = bandsOf([stock(1, '8.0000', '4.0000'), stock(2, '2.0000', '1.0000')]);
    expect(large!.left).toBe(2 * large!.right);
    expect(large!.left).toBe(4 * small!.left);
  });

  it('join the smallest beyond twelve and add their weights exactly', () => {
    const bands = bandsOf(
      Array.from({ length: 14 }, (_, index) => stock(index, '0.1000', '0.2000')),
    );
    expect(bands).toHaveLength(12);
    expect(bands.at(-1)).toMatchObject({
      name: '3 more shared stocks',
      firstPercent: '0.3000',
      secondPercent: '0.6000',
    });
    expect(addPercents(['0.1000', '0.2000'])).toBe('0.3000');
  });
});

describe('Stock Overlap page', () => {
  it('starts with a search and asks for nothing before the second fund', async () => {
    const calls = stubApi();
    const router = renderApp('/overlap?schemes=DEMO-101');
    expect(await screen.findByText('Add one more fund to compare')).toBeVisible();
    expect(calls().some((address) => address.includes('/funds/overlap'))).toBe(false);
    await userEvent.type(screen.getByRole('searchbox', { name: /Find a fund/ }), 'demo{Enter}');
    await userEvent.click(await screen.findByRole('button', { name: /Add Demo Beta/ }));
    expect(await heatmap()).toBeVisible();
    expect(router.state.location.pathname + router.state.location.search).toBe(
      '/overlap?schemes=DEMO-101,DEMO-201',
    );
  });

  it('shows the overlap, the weights behind it and the dates', async () => {
    stubApi();
    renderApp(TWO);
    // 8.1 + 5.6 + 6.1 + 2.2 + 3.1 + 1.2
    expect(
      await screen.findByRole('heading', { name: /^26\.30%.*in the same 6 shares/ }),
    ).toBeVisible();
    expect(screen.getByText('33.20%')).toBeVisible();
    expect(screen.getByText('28.40%')).toBeVisible();
    expect(screen.getByText(/1 more in common without a disclosed weight/)).toBeVisible();
    expect(
      screen.getByText(/From portfolios disclosed as of 31 Oct 2026 and 30 Nov 2026/),
    ).toHaveTextContent('not live positions');
    expect(screen.getByText(/does not know what anybody has invested/)).toBeVisible();
    const bands = within(await chart()).getAllByRole('listitem');
    expect(bands[0]).toHaveTextContent('Demo Bank Limited 9.40%');
    expect(bands[0]).toHaveTextContent('8.10%');
  });

  it('says that dates differ, that a portfolio is late and that shares are unmatched', async () => {
    stubApi();
    renderApp(TWO);
    expect(await screen.findByText('Keep this in mind')).toBeVisible();
    expect(screen.getByText('Newer one is due')).toBeVisible();
    expect(screen.getByText(/no valid ISIN in the file/)).toHaveTextContent('1.50%');
  });

  it('chooses the highest pair, and keeps another choice in the address', async () => {
    stubApi();
    const router = renderApp(THREE);
    const pairs = within(await screen.findByRole('list', { name: 'Pairs of funds' }));
    const [highest, second] = pairs.getAllByRole('button');
    expect(highest).toHaveAttribute('aria-pressed', 'true');
    await userEvent.click(second!);
    expect(second).toHaveAttribute('aria-pressed', 'true');
    expect(router.state.location.search).toMatch(/&pair=DEMO-\d,DEMO-\d$/);
  });

  it('has a heatmap that never shows a missing weight as zero', async () => {
    stubApi();
    renderApp(THREE);
    const table = within(await heatmap());
    expect(table.getByRole('row', { name: /Demo Tiny/ })).toHaveTextContent(
      'Held, weight not given',
    );
    expect(table.getByRole('row', { name: /Demo Pharma/ })).toHaveTextContent('Not held');
    expect(table.getByRole('row', { name: /Demo Cement/ })).toHaveTextContent(
      'ISIN changed from INE000X01006 on 12 Nov 2026',
    );
    await userEvent.click(table.getByRole('button', { name: 'Share' }));
    expect(table.getAllByRole('rowheader')[0]).toHaveTextContent('Demo Bank');
  });

  it('shows sector overlap and says why it can be too low', async () => {
    stubApi();
    renderApp(TWO);
    const heading = await screen.findByRole('heading', { name: 'Sector overlap' });
    const card = within(heading.closest('section')!);
    // 21.3 + 9.8 + 8.1 + 4.3
    expect(card.getByText('43.50%')).toBeVisible();
    expect(card.getByText(/in their own words/)).toBeVisible();
  });

  it.each([
    ['NO_PORTFOLIO', /no portfolio that FundPulse can use/],
    ['NO_SHARES', /no Indian shares that can be matched/],
  ])('gives the reason instead of a percentage: %s', async (unavailableReason, text) => {
    const body = overlap(['DEMO-1', 'DEMO-2']);
    Object.assign(body.data.pairs[0]!, {
      overlapPercent: null,
      firstInCommonPercent: null,
      secondInCommonPercent: null,
      sectorOverlapPercent: null,
      unavailableReason,
      commonStocks: [],
      commonSectors: [],
    });
    stubApi(() => body);
    renderApp(TWO);
    expect(await screen.findByText(text)).toBeVisible();
    expect(screen.queryByText('0.00%')).not.toBeInTheDocument();
  });

  it('shows a real zero when two funds share nothing', async () => {
    const body = overlap(['DEMO-1', 'DEMO-2'], { sharedStocks: [] });
    Object.assign(body.data.pairs[0]!, {
      overlapPercent: '0.0000',
      firstInCommonPercent: '0.0000',
      secondInCommonPercent: '0.0000',
      commonStocks: [],
    });
    stubApi(() => body);
    renderApp(TWO);
    expect(await screen.findByRole('heading', { name: /^0\.00%.*none in common/ })).toBeVisible();
    expect(screen.getByText('These portfolios have no shares in common.')).toBeVisible();
  });

  it('explains unknown codes and errors', async () => {
    let status = 404;
    stubApi(() => new Response('{}', { status }));
    const router = renderApp(TWO);
    expect(await screen.findByText('None of these funds is available')).toBeVisible();
    status = 400;
    await router.navigate('/overlap?schemes=DEMO-4,DEMO-5');
    expect(await screen.findByRole('button', { name: 'Try again' })).toBeVisible();
  });

  it('is linked from the comparison with the same funds', async () => {
    stubApi();
    renderApp('/compare?schemes=DEMO-1,DEMO-2');
    expect(await screen.findByRole('link', { name: /See every shared stock/ })).toHaveAttribute(
      'href',
      expect.stringContaining('/overlap?schemes=DEMO-1,DEMO-2'),
    );
  });
});
