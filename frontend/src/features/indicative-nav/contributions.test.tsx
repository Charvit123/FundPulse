import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { ESTIMATE_DISCLAIMER } from '@/components/EstimateDisclaimer';
import {
  alphaEstimate,
  contributions,
  demoBody,
  estimateBasis,
  estimateDetail,
  noContributions,
  noEstimate,
} from '@/test/fixtures';
import { jsonResponse, renderApp } from '@/test/render-app';
import { parseContributions } from './contribution-data';

vi.mock('@/components/chart/draw-chart', () => ({
  drawChart: () => ({ show: () => {}, remove: () => {} }),
}));

/** Opens the estimate section of a fund whose contributions are answered as given. */
function open(answer: () => unknown = contributions, estimate: object = alphaEstimate) {
  const fetchMock = vi.fn<typeof fetch>((input) => {
    const address = input as string;
    const body = address.endsWith('/contributions')
      ? answer()
      : address.endsWith('/DEMO-101/indicative-nav')
        ? estimateDetail(estimate)
        : demoBody(address);
    return Promise.resolve(body instanceof Response ? body : jsonResponse(body));
  });
  vi.stubGlobal('fetch', fetchMock);
  renderApp('/funds/DEMO-101/estimate');
}

const findCard = async (text: string | RegExp) =>
  (await screen.findByText(text)).closest('section')!;
const card = () => findCard(/^In percentage points of the fund/);
const findTable = (name: string) => screen.findByRole('table', { name });

describe('contributions response', () => {
  it('keeps values as text', () => {
    const { parts } = parseContributions(contributions());
    expect(parts).toMatchObject({ totalPercent: '0.98152174', assumedPercent: '0.07852174' });
  });

  it('is refused when it could be misread', () => {
    const { data } = contributions();
    const parse = (change: object) => parseContributions(contributions(change));
    expect(() => parse({ totals: null })).toThrow();
    expect(() => parse({ others: null })).toThrow();
    expect(() => parse({ unavailableReason: 'SOMETHING_NEW' })).toThrow();
    const share = data.contributions[0]!;
    expect(() => parse({ contributions: [{ ...share, contributionPercent: null }] })).toThrow();
    expect(() => parse({ contributions: [{ ...share, previousClose: null }] })).toThrow();
    expect(() => parse({ contributions: [{ ...share, problem: 'NO_PRICE' }] })).toThrow();
    expect(() => parse({ missing: [{ ...data.missing[0]!, problem: null }] })).toThrow();
  });
});

describe('contributions of one fund', () => {
  it('shows rises, falls, the assumed part and a total that equals the estimate', async () => {
    open();
    const section = within(await card());
    const row = (name: string) => section.getByText(name).closest('li');
    expect(row('Demo Bank Limited')).toHaveTextContent(
      /58\.70% of the fund, price \+2\.00%\+1\.174$/,
    );
    expect(row('Demo Software Limited')).toHaveTextContent(/-0\.271$/);
    expect(row('Other shares with a price')).toHaveTextContent(/1 share0\.000$/);
    expect(row('Assumed for shares without a usable price')).toHaveTextContent(
      /7\.60% of the fund\+0\.079$/,
    );
    expect(row('Cash and other assets')).toHaveTextContent(/Assumed not to change0\.000$/);
    expect(section.getByText(/^Total, equal to/).closest('p')).toHaveTextContent(/\+0\.982$/);
  });

  it('says that they are estimates from a dated portfolio, not trades of the manager', async () => {
    open();
    const section = await card();
    expect(section).toHaveTextContent(
      /estimates from the portfolio disclosed for 30 Nov 2026 and prices up to 14:20 IST, 24 Dec 2026\./,
    );
    expect(section).toHaveTextContent(/do not show what the fund manager holds, buys or sells now/);
    expect(section).toHaveTextContent(/91\.99% of the shares, by weight, have a usable price/);
    expect(section).toHaveTextContent('Demo data, not a real estimate');
    expect(section).toHaveTextContent(ESTIMATE_DISCLAIMER);
  });

  it('lists the figures behind each contribution, and sorts them', async () => {
    open();
    const table = await findTable('Shares with a usable price');
    const names = () =>
      within(table)
        .getAllByRole('rowheader')
        .map((cell) => cell.textContent);
    expect(within(table).getAllByRole('row')[1]).toHaveTextContent(
      /Demo Bank.*57\.25%.*58\.70%.*₹510\.00.*14:20 IST.*\+2\.00%.*from ₹500\.00.*\+1\.174 est\./,
    );
    expect(names()[0]).toMatch(/Demo Bank/);
    await userEvent.click(within(table).getByRole('button', { name: 'Contribution, points' }));
    expect(names()[0]).toMatch(/Demo Software/);
  });

  it('shows ten shares until all are asked for', async () => {
    const share = contributions().data.contributions[0]!;
    open(() => contributions({ contributions: Array.from({ length: 12 }, () => share) }));
    const table = await findTable('Shares with a usable price');
    expect(within(table).getAllByRole('rowheader')).toHaveLength(10);
    await userEvent.click(screen.getByRole('button', { name: 'Show all 12' }));
    expect(within(table).getAllByRole('rowheader')).toHaveLength(12);
  });

  it('explains the shares without a usable price', async () => {
    const { missing } = contributions().data;
    const noWeight = { disclosedWeightPercent: null, weightPercent: null, problem: 'NO_WEIGHT' };
    open(() => contributions({ missing: [...missing, { ...missing[0]!, ...noWeight }] }));
    const table = await findTable('Shares without a usable price');
    expect(table).toHaveTextContent(/Demo Steel.*6\.20%.*Price too old, or trading suspended/);
    expect(table).toHaveTextContent(/Demo Tiny.*No valid ISIN disclosed.*Not available/);
    const section = table.closest('section')!;
    expect(section).toHaveTextContent(
      /moved \+1\.03%, the average.*With 7\.60% of the fund, that adds \+0\.079 points/,
    );
    expect(section).toHaveTextContent(/1 share has no disclosed weight/);
  });

  it('leaves out the assumed part when every share has a price', async () => {
    const { totals } = contributions().data;
    open(() =>
      contributions({
        missing: [],
        totals: { ...totals, assumedPercent: '0.00000000', missingWeightPercent: '0.0000' },
      }),
    );
    expect(await card()).not.toHaveTextContent('Assumed for shares');
    expect(screen.queryByText('Shares without a usable price')).not.toBeInTheDocument();
  });

  it('says so when no share fell', async () => {
    open(() => contributions({ topNegative: [] }));
    expect(await screen.findByText('No share lowered the estimate.')).toBeVisible();
  });

  it('shows no contribution for a withheld estimate, only the missing shares', async () => {
    const withheld = noEstimate('WITHHELD', 'LOW_COVERAGE', 'DEMO-101');
    open(() => noContributions('ESTIMATE_WITHHELD', withheld), withheld);
    const section = await findCard(/The estimate is withheld, so its parts/);
    expect(section).not.toHaveTextContent('Largest rises');
    expect(screen.queryByRole('table', { name: 'Shares with a usable price' })).toBeNull();
    const table = await findTable('Shares without a usable price');
    expect(table.closest('section')).not.toHaveTextContent('The estimate assumes');
  });

  it('hides parts that do not add up', async () => {
    open(() => noContributions('NOT_RECONCILED'));
    expect(await findCard(/do not add up to the estimate/)).not.toHaveTextContent('Largest rises');
  });

  it('warns about old prices', async () => {
    const stale = { ...alphaEstimate, basis: { ...estimateBasis, freshness: 'STALE' } };
    open(() => contributions({ estimate: stale }), stale);
    expect(await screen.findByText(/too old to say which shares move the fund/)).toBeVisible();
  });

  it('offers to try again after a failure, and keeps the estimate', async () => {
    let fails = true;
    open(() => (fails ? new Response('{}', { status: 400 }) : contributions()));
    const retry = await screen.findByRole('button', { name: 'Try again' });
    expect(screen.getByText('An estimate, not an official NAV')).toBeVisible();
    fails = false;
    await userEvent.click(retry);
    expect(await card()).toBeVisible();
  });
});
