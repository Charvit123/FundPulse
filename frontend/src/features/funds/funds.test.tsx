import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { alphaFund, demoBody, fundList } from '@/test/fixtures';
import { jsonResponse, renderApp } from '@/test/render-app';
import { readSearch, toApiParams, writeSearch } from './explorer-search';
import { parseFundList } from './fund-data';

function stubApi(funds?: () => Response, amcs?: unknown) {
  const fetchMock = vi.fn<typeof fetch>((input) => {
    const address = input as string;
    if (funds && /\/funds\?/.test(address)) return Promise.resolve(funds());
    const body = amcs && address.endsWith('/amcs') ? amcs : demoBody(address);
    return Promise.resolve(jsonResponse(body));
  });
  vi.stubGlobal('fetch', fetchMock);
  /** Query of the latest request for funds. */
  return () => {
    const addresses = fetchMock.mock.calls.map(([input]) => input as string);
    const last = addresses.filter((address) => /\/funds\?/.test(address)).at(-1);
    return new URLSearchParams(last?.split('?')[1]);
  };
}

const row = (name: RegExp) => screen.findByRole('row', { name });
const noFunds = () => jsonResponse(fundList([]));

describe('address of the explorer', () => {
  it('survives reading and writing', () => {
    const address =
      'q=small+%26+mid&amc=demo-alpha&plan=direct&sort=amc&direction=desc&page=3&size=50';
    expect(writeSearch(readSearch(new URLSearchParams(address))).toString()).toBe(address);
  });

  it('ignores values that are not valid', () => {
    const edited = new URLSearchParams('amc=A!&plan=gold&sort=nav&direction=up&page=0&size=7');
    expect(writeSearch(readSearch(edited)).toString()).toBe('');
  });

  it('counts pages from 0 for the API', () => {
    const search = readSearch(new URLSearchParams('page=2&option=idcw'));
    expect(toApiParams(search)).toMatchObject({ page: 1, option: 'IDCW', sort: 'NAME' });
  });
});

describe('fund response', () => {
  it('is refused when a required field is missing or unknown', () => {
    expect(parseFundList(fundList([alphaFund])).funds[0]?.amcName).toBe('Demo Alpha Mutual Fund');
    expect(() => parseFundList(fundList([{ ...alphaFund, name: undefined }]))).toThrow();
    expect(() => parseFundList(fundList([{ ...alphaFund, status: 'NEW' }]))).toThrow();
    expect(() => parseFundList({ data: [] })).toThrow();
  });
});

describe('fund explorer', () => {
  it('shows funds with their plans, status, source and demo label', async () => {
    stubApi();
    renderApp('/funds');
    const alpha = within(await row(/Demo Alpha Large Cap/));
    expect(alpha.getByText('DEMO-102').closest('li')).toHaveTextContent('Regular, Monthly IDCW');
    expect(alpha.getByText('Active')).toBeVisible();
    const beta = within(await row(/Demo Beta Series 1/));
    expect(beta.getByText('Not available')).toBeVisible();
    expect(beta.getByText('Merged')).toBeVisible();
    expect(beta.getByText(/Plan and option not stated/)).toBeVisible();
    expect(screen.getByText('60 funds')).toBeVisible();
    expect(screen.getByText('Source: Test fixture')).toBeVisible();
    expect(screen.getAllByText('Demo data, not real funds').length).toBeGreaterThan(0);
  });

  it('sends filters, sorting and pages to the API and keeps them in the address', async () => {
    const lastQuery = stubApi();
    const router = renderApp('/funds?page=2');
    await row(/Demo Alpha/);
    expect(lastQuery().get('page')).toBe('1');

    await userEvent.selectOptions(screen.getByLabelText('AMC'), 'Demo Beta Mutual Fund');
    expect(router.state.location.search).toBe('?amc=demo-beta');
    await userEvent.type(screen.getByRole('searchbox', { name: /scheme code/ }), 'large{Enter}');
    await userEvent.click(screen.getByRole('button', { name: 'Category' }));
    await userEvent.click(screen.getByRole('button', { name: 'Category' }));
    await userEvent.click(screen.getByRole('button', { name: 'Next' }));
    expect(router.state.location.search).toBe(
      '?q=large&amc=demo-beta&sort=category&direction=desc&page=2',
    );
    await waitFor(() =>
      expect(Object.fromEntries(lastQuery())).toEqual({
        q: 'large',
        amc: 'demo-beta',
        sort: 'CATEGORY',
        direction: 'DESC',
        page: '1',
        size: '25',
      }),
    );

    await userEvent.click(screen.getByRole('button', { name: 'Clear all filters' }));
    expect(router.state.location.search).toBe('?sort=category&direction=desc');
    expect(screen.getByRole('searchbox', { name: /scheme code/ })).toHaveValue('');
  });

  it('says that there is no fund data, rather than no match', async () => {
    stubApi(noFunds, { data: [], meta: {} });
    renderApp('/funds?q=alpha');
    expect(await screen.findByText('No fund data is available yet')).toBeVisible();
  });

  it('offers to clear filters that match nothing', async () => {
    stubApi(noFunds);
    const router = renderApp('/funds?plan=direct');
    expect(await screen.findByText('No funds match these filters')).toBeVisible();
    await userEvent.click(screen.getAllByRole('button', { name: 'Clear all filters' })[1]!);
    expect(router.state.location.search).toBe('');
  });

  it('leads back from a page after the last one', async () => {
    stubApi(() => jsonResponse(fundList([], 60)));
    const router = renderApp('/funds?page=9');
    await userEvent.click(await screen.findByRole('button', { name: 'Go to the first page' }));
    expect(router.state.location.search).toBe('');
  });

  it('shows an error with a retry, and keeps the filters usable', async () => {
    let works = false;
    stubApi(() =>
      works ? jsonResponse(fundList([alphaFund])) : jsonResponse({}, { status: 404 }),
    );
    renderApp('/funds');
    await screen.findByRole('alert');
    expect(screen.getByLabelText('Plan')).toBeEnabled();
    works = true;
    await userEvent.click(screen.getByRole('button', { name: 'Try again' }));
    expect(await row(/Demo Alpha/)).toBeVisible();
    expect(screen.getByText('1 fund')).toBeVisible();
  });
});
