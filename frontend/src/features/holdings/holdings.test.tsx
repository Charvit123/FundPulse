import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { formatCrore, formatQuantity, formatWeight } from '@/lib/format';
import { demoBody, noPortfolio, portfolio } from '@/test/fixtures';
import { jsonResponse, renderApp } from '@/test/render-app';
import { parsePortfolio } from './holdings-data';

const TAB = '/funds/DEMO-101/holdings';

/** Answers like the API, apart from the portfolio when one is given. */
function stubApi(answer?: unknown) {
  vi.stubGlobal(
    'fetch',
    vi.fn<typeof fetch>((input) => {
      const address = input as string;
      const isPortfolio = address.split('?')[0]!.endsWith('/holdings');
      const body = isPortfolio && answer !== undefined ? answer : demoBody(address);
      return Promise.resolve(body instanceof Response ? body : jsonResponse(body));
    }),
  );
}

const table = () => screen.findByRole('table', { name: 'Disclosed holdings' });
const names = async () =>
  within(await table())
    .getAllByRole('rowheader')
    .map((cell) => cell.textContent);

describe('amounts', () => {
  it.each([
    ['8.0149', '8.01%'],
    ['-0.7500', '-0.75%'],
    ['0.0000', '0.00%'],
    // A small weight is not shown as zero.
    ['0.0040', '0.004%'],
    ['-0.0040', '-0.004%'],
  ])('shows the weight %s as %s', (value, shown) => {
    expect(formatWeight(value)).toBe(shown);
  });

  it('shows rupees in crore and quantities with Indian separators', () => {
    expect(formatCrore('502550000')).toBe('50.26');
    expect(formatCrore('123456700000')).toBe('12,345.67');
    expect(formatCrore('10000')).toBe('0.001');
    expect(formatQuantity('1234567.125')).toBe('12,34,567.125');
  });
});

describe('portfolio response', () => {
  it('is refused without a portfolio or a reason, or with unknown values', () => {
    expect(parsePortfolio(portfolio()).holdings).toHaveLength(5);
    expect(() => parsePortfolio(portfolio('2026-11-30', { disclosure: null }))).toThrow();
    expect(() => parsePortfolio(noPortfolio('SOMETHING'))).toThrow();
    const [first] = portfolio().data.holdings;
    const withLine = (change: object) =>
      portfolio('2026-11-30', { holdings: [{ ...first, ...change }] });
    expect(() => parsePortfolio(withLine({ weightPercent: 60.1 }))).toThrow();
    expect(() => parsePortfolio(withLine({ stockMatch: null }))).toThrow();
  });

  it('is refused with a link that is not https', () => {
    const body = portfolio();
    body.data.disclosure.sourceUrl = 'javascript:alert(1)';
    expect(() => parsePortfolio(body)).toThrow();
  });
});

describe('holdings of a fund', () => {
  it('shows the disclosure date, its age and that these are not live positions', async () => {
    stubApi();
    renderApp(TAB);
    expect(
      await screen.findByRole('heading', { name: 'Portfolio disclosed as of 30 Nov 2026' }),
    ).toBeInTheDocument();
    expect(screen.getByText('26 days old')).toBeInTheDocument();
    expect(screen.getByText(/These are not live positions/)).toBeInTheDocument();
    expect(screen.getByText('8 Dec 2026')).toBeInTheDocument();
    // As disclosed, not adjusted to 100%.
    expect(screen.getByText('99.70%')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Where the file was published/ })).toHaveAttribute(
      'href',
      'https://alpha.example/portfolio',
    );
  });

  it('keeps lines that have no match, no weight or no valid ISIN', async () => {
    stubApi();
    renderApp(TAB);
    expect(await names()).toHaveLength(5);
    const row = async (name: RegExp) => within(await table()).getByRole('row', { name });
    expect(await row(/Demo Bank/)).toHaveTextContent('DEMOBANK');
    expect(await row(/Demo Bank/)).toHaveTextContent('50.26');
    expect(await row(/Demo Software/)).toHaveTextContent('INE000X01099 (not a valid ISIN)');
    expect(await row(/Demo Tiny/)).toHaveTextContent('Shown as “^”');
    expect(await row(/Demo Tiny/)).toHaveTextContent('Not available');
    expect(screen.getByText(/2 shares are not matched with a listed stock/)).toBeInTheDocument();
    expect(screen.getByText('Not stated')).toBeInTheDocument();
  });

  it('sorts the lines, with missing weights last', async () => {
    stubApi();
    renderApp(TAB);
    await userEvent.click(within(await table()).getByRole('button', { name: 'Weight' }));
    const sorted = await names();
    expect(sorted[0]).toBe('Net payables');
    expect(sorted.at(-1)).toContain('Demo Tiny');
  });

  it('shows long portfolios in pages', async () => {
    const [first] = portfolio().data.holdings;
    const holdings = Array.from({ length: 30 }, (_, at) => ({ ...first, name: `Demo ${at}` }));
    stubApi(portfolio('2026-11-30', { holdings }));
    renderApp(TAB);
    expect(await names()).toHaveLength(25);
    await userEvent.click(screen.getByRole('button', { name: 'Next' }));
    expect(await names()).toHaveLength(5);
  });

  it('opens an earlier portfolio and says that it is not the latest', async () => {
    stubApi();
    const router = renderApp(TAB);
    await screen.findByRole('option', { name: '31 Oct 2026' });
    await userEvent.selectOptions(screen.getByLabelText('Portfolio date'), '2026-10-31');
    expect(
      await screen.findByText(
        'You are viewing the portfolio of 31 Oct 2026. The latest is 30 Nov 2026.',
      ),
    ).toBeInTheDocument();
    expect(router.state.location.search).toBe('?asOf=2026-10-31');
    await userEvent.selectOptions(screen.getByLabelText('Portfolio date'), '2026-11-30');
    expect(router.state.location.search).toBe('');
  });

  it('leads from an unknown date to the latest portfolio', async () => {
    stubApi(jsonResponse({ detail: 'No portfolio' }, { status: 404 }));
    const router = renderApp(`${TAB}?asOf=2020-01-31`);
    await userEvent.click(await screen.findByRole('button', { name: 'Show the latest portfolio' }));
    expect(router.state.location.search).toBe('');
  });

  it('warns when a newer portfolio should have arrived', async () => {
    stubApi(portfolio('2026-11-30', { overdue: true, ageDays: 46 }));
    renderApp(TAB);
    expect(
      await screen.findByText('A newer portfolio should be available by now'),
    ).toBeInTheDocument();
  });

  it('shows no weights by type when the source does not allow calculations', async () => {
    stubApi(portfolio('2026-11-30', { summary: null }));
    renderApp(TAB);
    expect(await names()).toHaveLength(5);
    expect(screen.queryByRole('heading', { name: 'Asset types' })).not.toBeInTheDocument();
    expect(screen.getByText('100.00%')).toBeInTheDocument();
  });

  it.each([
    ['AMC_NOT_COVERED', /selected fund houses only/],
    ['NOT_PERMITTED', /does not permit/],
    ['NOT_RECEIVED', /has been read/],
  ])('says why there are no holdings: %s', async (reason, text) => {
    stubApi(noPortfolio(reason));
    renderApp(TAB);
    expect(await screen.findByText(text)).toBeInTheDocument();
    expect(screen.queryByRole('table')).not.toBeInTheDocument();
  });

  it('keeps the section when the plan changes', async () => {
    stubApi();
    const router = renderApp(TAB);
    await userEvent.click(await screen.findByRole('link', { name: /DEMO-102/ }));
    expect(router.state.location.pathname).toBe('/funds/DEMO-102/holdings');
  });
});
