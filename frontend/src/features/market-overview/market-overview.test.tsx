import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { ESTIMATE_DISCLAIMER } from '@/components/EstimateDisclaimer';
import { demoBody, emptyMarketOverview, marketEstimates, marketOverview } from '@/test/fixtures';
import { jsonResponse, renderApp } from '@/test/render-app';
import {
  dataAges,
  describeHours,
  describeMissing,
  describeNotice,
  headline,
} from './describe-overview';
import { parseOverview, type MarketEstimates } from './overview-data';

vi.mock('@/components/chart/draw-chart', () => ({
  drawChart: () => ({ show: vi.fn(), remove: vi.fn() }),
}));

/** @param overview the body of the overview, or a response with an error */
function stubApi(overview: unknown = marketOverview()) {
  const fetchMock = vi.fn<typeof fetch>((input) => {
    const address = input as string;
    const body = address.endsWith('/market/overview') ? overview : demoBody(address);
    return Promise.resolve(body instanceof Response ? body.clone() : jsonResponse(body));
  });
  vi.stubGlobal('fetch', fetchMock);
  return () =>
    fetchMock.mock.calls
      .map(([input]) => input as string)
      .filter((address) => address.includes('/market/'));
}

const parsed = (change: object = {}) => parseOverview(marketOverview(change));
const estimatesOf = (change: object = {}) =>
  parsed({ estimates: { ...marketEstimates, ...change } }).estimates as MarketEstimates;
const withBasis = (basis: object, change: object = {}) =>
  estimatesOf({ ...change, basis: { ...marketEstimates.basis, ...basis } });
const list = (name: string) => screen.findByRole('list', { name });
const rowsOf = async (name: string) =>
  within(await screen.findByRole('table', { name }))
    .getAllByRole('rowheader')
    .map((cell) => cell.textContent);

describe('overview response', () => {
  it('keeps percentages as text and separates estimates from official returns', () => {
    const overview = parsed();
    expect(overview.estimates).toMatchObject({ medianPercent: '0.2712' });
    expect(overview.categories).toMatchObject({ endDate: '2026-12-23' });
  });

  it('is refused when a figure or a reason is not what the API promises', () => {
    expect(() => estimatesOf({ medianChangePercent: 0.27 })).toThrow('Expected text');
    expect(() => estimatesOf({ direction: 'BULLISH' })).toThrow('Expected one of');
    expect(() => estimatesOf({ basis: null })).toThrow('Expected an object');
    expect(() => estimatesOf({ unavailableReason: 'BROKEN' })).toThrow('Expected one of');
  });
});

describe('headline', () => {
  const today = '2026-12-24';

  it.each([
    ['MOSTLY_UP', 'Most equity funds are estimated to be up today'],
    ['MOSTLY_DOWN', 'Most equity funds are estimated to be down today'],
    ['MOSTLY_UNCHANGED', 'Most equity funds are estimated to be unchanged today'],
    ['MIXED', 'Estimates for equity funds are mixed today'],
    [null, 'No equity fund has a reliable estimate at this time'],
  ])('for %s', (direction, words) => {
    expect(headline(estimatesOf({ direction }), today)).toBe(words);
  });

  it('never says "today" or "are" for an earlier day, old prices or a closed session', () => {
    expect(headline(estimatesOf(), '2026-12-25')).toBe(
      'Most equity funds were estimated to be up on 24 Dec 2026',
    );
    expect(headline(withBasis({ freshness: 'STALE' }), today)).toBe(
      'Most equity funds were estimated to be up at 14:20 IST',
    );
    expect(headline(withBasis({ sessionEnded: true }), today)).toBe(
      'Most equity funds were estimated to be up at today’s close',
    );
  });
});

describe('words about the data', () => {
  it('give the reasons for missing estimates', () => {
    expect(describeMissing(estimatesOf())).toBe(
      '2 funds have no estimate: too few usable prices (1), no portfolio (1).',
    );
    const funds = { ...marketEstimates.funds, withoutEstimate: 0 };
    expect(describeMissing(estimatesOf({ funds, withoutEstimate: [] }))).toBeNull();
  });

  it('use one fund in the singular', () => {
    expect(describeNotice({ kind: 'FUNDS_WITHOUT_ESTIMATE', funds: 1 })).toBe(
      '1 fund has no estimate and is not counted as up or down.',
    );
  });

  it('describe a session with and without hours', () => {
    const { session } = parsed();
    expect(describeHours(session)).toBe('09:15 to 15:30 IST, closing auction to 15:40 IST');
    expect(describeHours({ ...session, state: 'HOLIDAY', hours: null, holiday: 'Christmas' })).toBe(
      'Christmas',
    );
    expect(describeHours({ ...session, state: 'WEEKEND', hours: null })).toBe('No trading today');
  });

  it('state the age of each kind of data', () => {
    expect(dataAges(parsed())).toEqual([
      { label: 'Stock prices', age: '15 min old', detail: '14:20 IST', late: false },
      {
        label: 'Official NAV',
        age: '1 day old',
        detail: '23 Dec 2026, older for 1 fund',
        late: false,
      },
      {
        label: 'Fund portfolios',
        age: '24 days old',
        detail: '30 Nov 2026, oldest 15 Nov 2026',
        late: false,
      },
      { label: 'Market indices', age: 'Not licensed', detail: 'No levels are shown', late: false },
    ]);
  });

  it('mark NAVs and portfolios as late only when no fund is up to date', () => {
    const { freshness } = marketOverview().data;
    const ages = dataAges(
      parsed({
        freshness: {
          ...freshness,
          officialNavs: { ...freshness.officialNavs, newest: '2026-12-22', upToDate: 0, late: 12 },
          portfolios: { ...freshness.portfolios, overdue: 11 },
        },
      }),
    );
    expect(ages.map(({ late }) => late)).toEqual([false, true, true, false]);
  });

  it.each([
    ['2026-12-24T12:06:00Z', '3 hours old'],
    // 01:00 of the next day in India, although it is still the 24th in UTC.
    ['2026-12-24T19:30:00Z', '1 day old'],
    ['2026-12-27T05:00:00Z', '3 days old'],
  ])('counts days in India, at %s', (createdAt, age) => {
    expect(dataAges(parsed({ createdAt }))[0]!.age).toBe(age);
  });
});

describe('dashboard', () => {
  it('shows the short lists from one request', async () => {
    const requests = stubApi();
    renderApp();
    await screen.findByText('Most equity funds are estimated to be up today');
    expect(screen.getByText(ESTIMATE_DISCLAIMER)).toBeVisible();
    expect(within(await list('Largest estimated rises')).getAllByRole('listitem')).toHaveLength(3);
    const falls = within(await list('Largest estimated falls')).getAllByRole('listitem');
    expect(falls).toHaveLength(2);
    expect(falls[0]).toHaveTextContent('Demo Coastal Small Cap Fund');
    expect(falls[0]).toHaveTextContent('-0.88% est.');
    expect(screen.getByText('5 up')).toBeVisible();
    expect(screen.getByText('2 down')).toBeVisible();
    expect(screen.queryByText('0 unchanged')).not.toBeInTheDocument();
    expect(screen.getByText('24 days old')).toBeVisible();
    expect(requests()).toEqual(['/api/v1/market/overview']);
  });

  it('labels official returns as such, with no estimate among them', async () => {
    const { categories } = marketOverview().data;
    stubApi(marketOverview({ categories: { ...categories, demo: false } }));
    renderApp();
    const returns = await list('One-year return by category');
    expect(
      within(returns)
        .getAllByRole('listitem')
        .map((row) => row.textContent),
    ).toEqual(['Large Cap Fund+9.57%', 'Flexi Cap Fund+9.44%', 'Small Cap Fund-4.10%']);
    expect(returns).not.toHaveTextContent('est.');
    expect(screen.getByText('From official NAV')).toBeVisible();
    expect(screen.getByText(/median Direct Growth plan, to 23 Dec 2026/)).toBeVisible();
  });

  it('leaves out sectors without a movement and marks the others as estimates', async () => {
    stubApi();
    renderApp();
    const sectors = await list('Sectors');
    expect(sectors).not.toHaveTextContent('Finance');
    expect(within(sectors).getAllByRole('listitem')).toHaveLength(6);
    expect(within(sectors).getAllByText('est.')).toHaveLength(6);
  });

  it('gives reasons and no figures when there is no data, and leads to the sections', async () => {
    stubApi(emptyMarketOverview());
    renderApp();
    expect(await screen.findByText('Not available yet')).toBeVisible();
    expect(screen.getByText('Estimated movement today')).toBeVisible();
    expect(screen.getByText(/^Index levels such as those of Nifty or Sensex/)).toBeVisible();
    expect(screen.getAllByText('Not available')).toHaveLength(2);
    expect(document.querySelector('main')).not.toHaveTextContent('%');
    expect(
      within(screen.getByRole('main')).getByRole('link', { name: /Stock Overlap/ }),
    ).toBeVisible();
  });

  it('marks old prices as stale', async () => {
    stubApi(
      marketOverview({
        estimates: {
          ...marketEstimates,
          basis: { ...marketEstimates.basis, freshness: 'STALE' },
        },
        notices: [{ kind: 'ESTIMATES_STALE', funds: null }],
      }),
    );
    renderApp();
    const words = await screen.findByText('Most equity funds were estimated to be up at 14:20 IST');
    expect(words.closest('[data-surface]')).toHaveAttribute('data-surface', 'stale');
    const warning = screen.getByText('Read these figures with care');
    expect(warning.compareDocumentPosition(words)).toBe(Node.DOCUMENT_POSITION_FOLLOWING);
    // Every panel with estimates says when they are from.
    expect(screen.getAllByText(/14:20 IST, 24 Dec 2026/)).toHaveLength(4);
    expect(screen.getByText(/^The estimates were made from old prices/)).toBeVisible();
  });

  it('has no movers or median when every estimate is withheld', async () => {
    stubApi(
      marketOverview({
        estimates: {
          ...marketEstimates,
          funds: { total: 9, up: 0, down: 0, unchanged: 0, withoutEstimate: 9 },
          withoutEstimate: [{ reason: 'LOW_COVERAGE', funds: 9 }],
          direction: null,
          medianChangePercent: null,
          rises: [],
          falls: [],
          sectors: { funds: 0, fundsWithoutSectors: 0, sectors: [] },
        },
      }),
    );
    renderApp();
    await screen.findByText('No equity fund has a reliable estimate at this time');
    expect(screen.getByText('9 funds have no estimate: too few usable prices (9).')).toBeVisible();
    expect(screen.queryByText('Largest estimated rises')).not.toBeInTheDocument();
  });

  it('says so when the overview cannot be read', async () => {
    stubApi(new Response('{}', { status: 404 }));
    renderApp();
    expect(await screen.findByRole('alert')).toBeVisible();
    expect(screen.getByRole('button', { name: 'Try again' })).toBeVisible();
  });

  it('offers the values of the chart as a table', async () => {
    stubApi();
    renderApp();
    await userEvent.click(await screen.findByRole('button', { name: 'View as table' }));
    expect(await rowsOf('Median estimated movement during the day')).toEqual([
      '14:20 IST',
      '14:15 IST',
      '14:10 IST',
      '14:05 IST',
    ]);
  });
});

describe('market overview page', () => {
  it('uses the answer of the dashboard', async () => {
    const requests = stubApi();
    const router = renderApp();
    await screen.findByText('Most equity funds are estimated to be up today');
    await router.navigate('/market');
    await screen.findByRole('heading', { level: 1, name: 'Market Overview' });
    expect(await screen.findByText('Market open')).toBeVisible();
    expect(screen.getByText('28 Dec 2026, 09:15 IST')).toBeVisible();
    expect(requests()).toHaveLength(1);
  });

  it('has every mover and sector, with the dates behind them', async () => {
    stubApi();
    renderApp('/market');
    const rises = within(await list('Largest estimated rises')).getAllByRole('listitem');
    expect(rises).toHaveLength(4);
    expect(rises[1]).toHaveTextContent('Demo North Mutual Fund, Flexi Cap Fund');
    expect(rises[1]).toHaveTextContent('Coverage 91.99%, portfolio of 30 Nov 2026');
    expect(rises[1]).toHaveTextContent('Partial coverage');
    expect(await rowsOf('Estimated movement by sector')).toHaveLength(8);
    expect(screen.getByText('Too few usable prices')).toBeVisible();
    expect(screen.getByText(/1 more left out/)).toBeVisible();
  });

  it('asks for the movers of one category and keeps it in the address', async () => {
    const requests = stubApi();
    const router = renderApp('/market');
    const field = await screen.findByRole('combobox', { name: 'Category' });
    await userEvent.selectOptions(field, 'flexi-cap');
    expect(await screen.findByText('No fund is estimated to be down.')).toBeVisible();
    expect(within(await list('Largest estimated rises')).getAllByRole('listitem')).toHaveLength(1);
    expect(router.state.location.search).toBe('?category=flexi-cap');
    expect(requests()).toEqual([
      '/api/v1/market/overview',
      '/api/v1/market/movers?category=flexi-cap',
    ]);
    await userEvent.selectOptions(field, 'small-cap');
    expect(await screen.findByText('No fund of this category has an estimate.')).toBeVisible();
  });

  it('ignores an unknown category in the address', async () => {
    const requests = stubApi();
    renderApp('/market?category=no-such');
    await list('Largest estimated rises');
    expect(requests()).toHaveLength(1);
  });

  it('sorts categories by a period, with missing returns last', async () => {
    stubApi();
    renderApp('/market');
    expect((await rowsOf('Median return by category'))[0]).toContain('Flexi Cap Fund');
    const table = screen.getByRole('table', { name: 'Median return by category' });
    await userEvent.click(within(table).getByRole('button', { name: '5 years' }));
    const names = await rowsOf('Median return by category');
    expect(names.map((name) => name.replace('Equity Scheme', ''))).toEqual([
      'Flexi Cap Fund',
      'Large Cap Fund',
      'Small Cap Fund',
    ]);
    expect(within(table).getByText('1 to check')).toBeVisible();
    expect(within(table).getAllByText('4 of 5')).not.toHaveLength(0);
  });

  it('shows closing levels only when there are any', async () => {
    const level = {
      name: 'Demo 100 TRI',
      date: '2026-12-23',
      level: '31250.4500',
      previousDate: '2026-12-22',
      changePercent: '0.4200',
    };
    stubApi(marketOverview({ indices: { demo: true, unavailableReason: null, indices: [level] } }));
    renderApp('/market');
    const table = await screen.findByRole('table', { name: 'Closing levels of market indices' });
    expect(within(table).getByRole('rowheader')).toHaveTextContent('Demo 100 TRI');
    expect(within(table).getByRole('cell', { name: '31,250.45' })).toBeVisible();
    expect(table).toHaveTextContent('+0.42%since 22 Dec 2026');
    expect(screen.queryByText('Index levels are not licensed')).not.toBeInTheDocument();
  });

  it('explains each part without data', async () => {
    stubApi(emptyMarketOverview());
    renderApp('/market');
    expect(await screen.findByText('No estimates are available')).toBeVisible();
    expect(screen.getByText('No returns are available')).toBeVisible();
    expect(screen.getByText('Index levels are not licensed')).toBeVisible();
    expect(screen.queryByRole('table')).not.toBeInTheDocument();
  });
});
