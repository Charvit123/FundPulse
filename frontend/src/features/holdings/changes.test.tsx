import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { formatPointChange } from '@/lib/format';
import { changes, demoBody, noChanges } from '@/test/fixtures';
import { jsonResponse, renderApp } from '@/test/render-app';
import { parseChanges } from './changes-data';

const TAB = '/funds/DEMO-101/holdings';
const CHANGES = `${TAB}?view=changes`;

/** @param answer instead of the changes between the days in the address */
function stubApi(answer?: () => unknown) {
  const fetchMock = vi.fn<typeof fetch>((input) => {
    const address = input as string;
    const isChanges = address.split('?')[0]!.endsWith('/holdings/changes');
    const body = isChanges && answer ? answer() : demoBody(address);
    return Promise.resolve(body instanceof Response ? body : jsonResponse(body));
  });
  vi.stubGlobal('fetch', fetchMock);
}

const table = async () => within(await screen.findByRole('table', { name: 'Changes by security' }));
const row = async (name: RegExp) => (await table()).getByRole('row', { name });

describe('changes response', () => {
  it('needs two portfolios or a reason', () => {
    expect(parseChanges(changes()).holdings).toHaveLength(8);
    expect(parseChanges(noChanges('NO_EARLIER_PORTFOLIO')).unavailable).toBe(
      'NO_EARLIER_PORTFOLIO',
    );
    expect(() => parseChanges(changes(undefined, undefined, { earlier: null }))).toThrow();
    expect(() => parseChanges(noChanges('SOMETHING'))).toThrow();
  });

  it('shows differences as points, not as a percentage', () => {
    expect(formatPointChange('1.5000')).toBe('+1.50 points');
    expect(formatPointChange('-0.7500')).toBe('-0.75 points');
    expect(formatPointChange('0.0000')).toBe('0.00 points');
  });
});

describe('changes between two portfolios', () => {
  it('opens from the holdings and names both days', async () => {
    stubApi();
    const router = renderApp(TAB);
    await userEvent.click(await screen.findByRole('button', { name: 'Changes between dates' }));
    expect(
      await screen.findByRole('heading', {
        name: 'Portfolio of 30 Nov 2026 compared with 31 Oct 2026',
      }),
    ).toBeVisible();
    expect(router.state.location.search).toBe('?view=changes');
    const headers = (await table()).getAllByRole('columnheader').map((cell) => cell.textContent);
    expect(headers).toEqual([
      'Security',
      'Change',
      '31 Oct 2026',
      '30 Nov 2026',
      'Difference',
      'Quantity',
    ]);
  });

  it('does not describe the differences as trades', async () => {
    stubApi();
    renderApp(CHANGES);
    expect(await screen.findByText(/do not show when, or at what price/)).toBeVisible();
    await table();
    expect(document.querySelector('main')).not.toHaveTextContent(/\b(bought|sold|purchased)\b/i);
  });

  it('shows each kind of change without treating a missing line as zero', async () => {
    stubApi();
    renderApp(CHANGES);
    expect(await row(/Demo Motors/)).toHaveTextContent(/Not listed.*4\.20%/);
    expect(await row(/Demo Bank/)).toHaveTextContent('+1.50 points');
    expect(await row(/Demo Bank/)).toHaveTextContent(/Same.*1,00,000 to 1,00,000/);
    expect(await row(/Demo Tiny/)).toHaveTextContent('Weight not given');
    expect(await row(/Demo Digital/)).toHaveTextContent(
      'Named “Demo Software Limited” in the earlier file',
    );
  });

  it('separates a recorded new ISIN from a possible one', async () => {
    stubApi();
    renderApp(CHANGES);
    expect(await row(/Demo Cement/)).toHaveTextContent(
      'ISIN changed from INE000X01006 on 12 Nov 2026',
    );
    // The quantities before and after a split cannot be compared.
    expect(await row(/Demo Cement/)).toHaveTextContent('Not comparable');
    expect(await row(/^Demo Steel LimitedINE111X01029/)).toHaveTextContent('No source confirms it');
  });

  it('filters by the kind of change', async () => {
    stubApi();
    renderApp(CHANGES);
    const kinds = within(await screen.findByRole('group', { name: 'Kind of change' }));
    const isNew = kinds.getByRole('button', { name: '2New' });
    await userEvent.click(isNew);
    expect((await table()).getAllByRole('rowheader')).toHaveLength(2);
    await userEvent.click(isNew);
    expect((await table()).getAllByRole('rowheader')).toHaveLength(8);
  });

  it('shows sectors, asset types and lines that cannot be followed', async () => {
    stubApi();
    renderApp(CHANGES);
    const sectors = within(await screen.findByRole('table', { name: 'Changes by sectors' }));
    expect(sectors.getByRole('row', { name: /Paper/ })).toHaveTextContent('No longer listed');
    const types = within(screen.getByRole('table', { name: 'Changes by asset types' }));
    expect(types.getByRole('row', { name: /Cash/ })).toHaveTextContent('-2.50 points');
    expect(screen.getByText('Demo Unlisted Limited')).toBeVisible();
  });

  it('keeps chosen days in the address and offers only an earlier day before a later one', async () => {
    stubApi();
    const router = renderApp(`${CHANGES}&from=2026-09-30&to=2026-11-30`);
    const earlier = await screen.findByLabelText('Earlier portfolio');
    await within(earlier).findByRole('option', { name: '31 Oct 2026' });
    expect(within(earlier).queryByRole('option', { name: '30 Nov 2026' })).toBeNull();
    await userEvent.selectOptions(earlier, '2026-10-31');
    expect(router.state.location.search).toBe('?view=changes&from=2026-10-31&to=2026-11-30');
  });

  it.each([
    ['NO_EARLIER_PORTFOLIO', /only one portfolio/],
    ['AMC_NOT_COVERED', /selected fund houses only/],
    ['NOT_PERMITTED', /does not permit/],
    ['NOT_RECEIVED', /has been read/],
  ])('says why there is no comparison: %s', async (reason, text) => {
    stubApi(() => noChanges(reason));
    renderApp(CHANGES);
    expect(await screen.findByText(text)).toBeVisible();
    expect(screen.queryByRole('table')).not.toBeInTheDocument();
  });

  it('leads from days that cannot be compared to the latest two', async () => {
    stubApi(() => new Response('{}', { status: 404 }));
    const router = renderApp(`${CHANGES}&from=2020-01-31&to=2020-02-29`);
    await userEvent.click(
      await screen.findByRole('button', { name: 'Compare the two latest portfolios' }),
    );
    expect(router.state.location.search).toBe('?view=changes');
    expect(await screen.findByRole('button', { name: 'Try again' })).toBeVisible();
  });
});
