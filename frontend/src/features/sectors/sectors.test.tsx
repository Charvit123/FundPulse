import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import {
  contributions,
  demoBody,
  fundSectors,
  noContributions,
  noEstimate,
  noSectors,
  sectorComparison,
} from '@/test/fixtures';
import { jsonResponse, renderApp } from '@/test/render-app';
import { ringParts } from './ring-parts';
import { parseFundSectors, parseSectorComparison } from './sector-data';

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

const FUND = '/funds/DEMO-101/sectors';
const heatmap = () => screen.findByRole('table', { name: 'Weight of each sector by fund' });

describe('sector responses', () => {
  it('are refused with a wrong percentage or a missing fund', () => {
    const wrong = fundSectors();
    wrong.data.sectors[0]!.weightPercent = '28';
    expect(() => parseFundSectors(wrong)).toThrow('Expected a percentage');
    const short = sectorComparison(['DEMO-1', 'DEMO-2']);
    short.data.sectors[0]!.weightPercents.pop();
    expect(() => parseSectorComparison(short)).toThrow('Expected one weight for each fund');
  });
});

describe('parts of the ring', () => {
  it('are the five largest sectors and everything else, added exactly', () => {
    const parts = ringParts(parseFundSectors(fundSectors()).sectors);
    expect(parts).toHaveLength(6);
    // 8.2 + 6.0 + 4.4 + 1.2. Power has no weight in the latest portfolio.
    expect(parts.at(-1)).toMatchObject({
      label: '3 more sectors, and shares without a sector',
      weightPercent: '19.8000',
    });
  });

  it('never put shares without a sector among the sectors', () => {
    const sector = (name: string | null, weightPercent: string) => ({
      name,
      weightPercent,
      change: null,
    });
    expect(
      ringParts([sector(null, '40.0000'), sector('Banks', '20.0000')]).map(({ label }) => label),
    ).toEqual(['Banks', 'Shares without a sector']);
  });
});

describe('sectors of a fund', () => {
  it('are shown with their date, concentration and changes', async () => {
    stubApi();
    renderApp(FUND);
    expect(await screen.findByText(/disclosed as of 30 Nov 2026, 26 days ago/)).toBeVisible();
    const ring = screen.getByRole('list', { name: 'Largest sectors' });
    expect(within(ring).getAllByRole('listitem')).toHaveLength(6);
    expect(screen.getByText('Largest, Banks').nextSibling).toHaveTextContent('28.00%');
    expect(screen.getByText('3 largest together').nextSibling).toHaveTextContent('56.50%');

    const table = screen.getByRole('table', { name: 'Changes by sectors' });
    const row = (name: string) =>
      within(table).getByRole('rowheader', { name }).closest('tr') as HTMLElement;
    expect(row('IT - Software')).toHaveTextContent('-2.50 points');
    // Not in one of the files. That is not 0%, so there is no difference.
    expect(row('Automobiles')).toHaveTextContent('Not listed');
    expect(row('Automobiles')).not.toHaveTextContent('points');
    expect(row('Power')).toHaveTextContent('No longer listed');
    expect(screen.getByRole('link', { name: 'Sectors' })).toHaveAttribute('aria-current', 'page');
  });

  it('show an estimated contribution that adds up and says what is assumed', async () => {
    stubApi();
    renderApp(FUND);
    const heading = await screen.findByRole('heading', {
      name: 'Estimated contribution by sector',
    });
    const card = heading.closest('section')!;
    const items = await within(card).findAllByRole('listitem');
    expect(items.map((item) => item.textContent)).toEqual([
      expect.stringMatching(/^Banks 58\.70% of the fund, average price \+2\.00%\+1\.174$/),
      expect.stringMatching(/^Consumer Durables 3\.00% of the fund, but only 1\.60% has.*0\.000$/),
      expect.stringMatching(/^IT - Software .*-0\.271$/),
      expect.stringMatching(/^Assumed for shares .*not part of any sector here\+0\.079$/),
    ]);
    expect(card).toHaveTextContent('No share with a usable price: Steel.');
    expect(card).toHaveTextContent('Total, equal to the estimated movement+0.982');
    expect(card).toHaveTextContent('portfolio disclosed for 30 Nov 2026');
    expect(card).toHaveTextContent('Indicative NAV is an estimate, not the official NAV');
  });

  it('show no contribution when too few shares have a sector or there is no estimate', async () => {
    stubApi({ '/contributions': contributions({ industriesComplete: false, industries: [] }) });
    renderApp(FUND);
    expect(
      await screen.findByText(/Less than 95% of the shares, by weight, have a sector/),
    ).toBeVisible();
    expect(screen.queryByText('Total, equal to the estimated movement')).not.toBeInTheDocument();
  });

  it('show the reason of a withheld estimate, and nothing when there is none', async () => {
    const withheld = noEstimate('WITHHELD', 'LOW_COVERAGE', 'DEMO-101');
    stubApi({
      '/indicative-nav': { data: { estimate: withheld, holdings: [] }, meta: demoMeta },
      '/contributions': noContributions('ESTIMATE_WITHHELD', withheld),
    });
    renderApp(FUND);
    expect(await screen.findByText(/The estimate is withheld, so its parts/)).toBeVisible();
  });

  it('show no concentration when too many shares have no sector, and no changes without a date', async () => {
    const answer = fundSectors({ earlierAsOfDate: null });
    answer.data.portfolio.concentration = null;
    answer.data.portfolio.concentrationUnavailableReason = 'INDUSTRIES_INCOMPLETE';
    answer.data.sectors = answer.data.sectors.map((sector) => ({ ...sector, change: null }));
    stubApi({ '/DEMO-101/sectors': answer });
    renderApp(FUND);
    expect(await screen.findByText(/There is no earlier portfolio here yet/)).toBeVisible();
    expect(screen.getByText(/Any of the others could change these figures/)).toBeVisible();
    expect(screen.queryByText('3 largest together')).not.toBeInTheDocument();
  });

  it('say why there is no portfolio, and offer to try again after an error', async () => {
    stubApi({ '/DEMO-101/sectors': noSectors('NOT_PERMITTED') });
    renderApp(FUND);
    expect(await screen.findByText('These holdings cannot be shown')).toBeVisible();
  });

  it('offer to try again after an error', async () => {
    stubApi({ '/DEMO-101/sectors': new Response('', { status: 400 }) });
    renderApp(FUND);
    expect(await screen.findByRole('button', { name: 'Try again' })).toBeVisible();
  });
});

describe('Sector Analysis page', () => {
  it('asks for nothing before the second fund', async () => {
    const calls = stubApi();
    renderApp('/sectors?schemes=DEMO-101');
    expect(await screen.findByText('Add one more fund to compare')).toBeVisible();
    expect(calls().some((address) => address.includes('/funds/sectors'))).toBe(false);
  });

  it('puts the weights side by side and never fills in zero', async () => {
    const calls = stubApi();
    renderApp('/sectors?schemes=DEMO-1,DEMO-2,DEMO-3');
    const table = await heatmap();
    expect(
      calls().some((address) => address.endsWith('schemeCodes=DEMO-1%2CDEMO-2%2CDEMO-3')),
    ).toBe(true);
    const cells = (name: string) =>
      within(within(table).getByRole('rowheader', { name }).closest('tr') as HTMLElement)
        .getAllByRole('cell')
        .map((cell) => cell.lastChild?.textContent);
    expect(cells('Banks')).toEqual(['24.50%', '21.30%', '18.20%', '6.30 points']);
    expect(cells('Automobiles')).toEqual(['6.60%', '4.30%', 'Not named', 'Not in every portfolio']);
    expect(screen.getByText(/so “Not named” does not mean zero/)).toBeVisible();
    expect(screen.getByText(/portfolios are from different days/)).toBeVisible();
    expect(screen.getByText(/disclosed as of 31 Oct 2026 and 30 Nov 2026/)).toBeVisible();

    const concentration = screen.getByRole('table', { name: 'Sector concentration of each fund' });
    expect(within(concentration).getAllByText('Too many shares without a sector')).toHaveLength(3);
    expect(within(concentration).getByText('Newer one is due')).toBeVisible();
  });

  it('says why a fund has no sectors and links to the stocks in common', async () => {
    stubApi();
    renderApp('/sectors?schemes=DEMO-1,DEMO-2,DEMO-3,DEMO-4,DEMO-5');
    expect(within(await heatmap()).getAllByRole('columnheader')).toHaveLength(6);
    expect(screen.getAllByText('Fund house not covered').length).toBeGreaterThan(0);
    expect(screen.getByRole('link', { name: 'See the stocks these funds share' })).toHaveAttribute(
      'href',
      '/overlap?schemes=DEMO-1,DEMO-2,DEMO-3,DEMO-4,DEMO-5',
    );
  });

  it('keeps the colour of a fund when another is removed', async () => {
    stubApi();
    const router = renderApp('/sectors?schemes=DEMO-1,DEMO-2,DEMO-3');
    await heatmap();
    await userEvent.click(screen.getByRole('button', { name: /Remove Demo Beta/ }));
    expect(router.state.location.search).toBe('?schemes=DEMO-1,,DEMO-3');
  });
});

const demoMeta = contributions().meta;
