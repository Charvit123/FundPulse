import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { alphaNav, demoBody, latestNav, navHistory } from '@/test/fixtures';
import { jsonResponse, renderApp } from '@/test/render-app';
import { parseLatestNav, parseNavHistory } from './nav-data';

/** Answers like the API, apart from the addresses that end as given. */
function stubApi(answers: Record<string, () => Response> = {}) {
  const fetchMock = vi.fn<typeof fetch>((input) => {
    const address = input as string;
    const path = address.split('?')[0]!;
    const special = Object.entries(answers).find(([end]) => path.endsWith(end));
    return Promise.resolve(special ? special[1]() : jsonResponse(demoBody(address)));
  });
  vi.stubGlobal('fetch', fetchMock);
  return () => fetchMock.mock.calls.map(([input]) => input as string);
}

describe('official NAV response', () => {
  it('keeps the published digits as text', () => {
    expect(parseLatestNav(latestNav()).nav?.value).toBe('31.4000');
  });

  it.each([
    { ...alphaNav, value: 31.4 },
    { ...alphaNav, value: 'N.A.' },
    { ...alphaNav, navDate: undefined },
    { ...alphaNav, receivedAt: 'yesterday' },
  ])('is refused when it is not valid: %o', (nav) => {
    expect(() => parseLatestNav(latestNav(nav))).toThrow();
    expect(() => parseNavHistory(navHistory([nav]))).toThrow();
  });
});

describe('fund page', () => {
  it('shows the official NAV as published, with its date, source and time', async () => {
    stubApi();
    renderApp('/funds/DEMO-101');
    expect(
      await screen.findByRole('heading', { level: 1, name: 'Demo Alpha Large Cap Fund' }),
    ).toBeVisible();
    const figure = await screen.findByText('₹31.4000', { selector: 'p' });
    expect(figure.parentElement).toHaveTextContent('Per unit, for 24 Dec 2026');
    expect(
      screen.getByText('Source: Test fixture. Received 24 Dec 2026, 21:00 IST.'),
    ).toBeVisible();
    expect(screen.getByText('Demo data, not a real NAV')).toBeVisible();
    expect(screen.queryByText('This NAV is older than expected')).not.toBeInTheDocument();
    const card = screen.getByRole('heading', { name: 'Official NAV' }).closest('section');
    expect(card).not.toHaveTextContent(/indicative|est\./i);
  });

  it('lists the history without days that have no NAV, and pages through it', async () => {
    const addresses = stubApi();
    const router = renderApp('/funds/DEMO-101');
    const table = await screen.findByRole('table', { name: 'Official NAV history' });
    const rows = within(table).getAllByRole('row').slice(1);
    expect(rows).toHaveLength(2);
    expect(rows[1]).toHaveTextContent(/22 Dec 2026.*Corrected.*₹31\.25/);

    await userEvent.click(screen.getByRole('button', { name: 'Next' }));
    expect(router.state.location.search).toBe('?page=2');
    expect(addresses().at(-1)).toMatch(/DEMO-101\/nav\/history\?page=1&size=25$/);
  });

  it('switches to the NAV of another plan, starting at its first page', async () => {
    const addresses = stubApi();
    const router = renderApp('/funds/DEMO-101?page=2');
    const plans = await screen.findByRole('navigation', { name: /Plans and options/ });
    expect(within(plans).getByRole('link', { name: /DEMO-101/ })).toHaveAttribute(
      'aria-current',
      'page',
    );
    await userEvent.click(within(plans).getByRole('link', { name: /Regular, Monthly IDCW/ }));
    expect(router.state.location.pathname + router.state.location.search).toBe('/funds/DEMO-102');
    await screen.findByRole('table');
    expect(addresses()).toContain('/api/v1/funds/DEMO-102/nav');
  });

  it('says when the NAV is late', async () => {
    stubApi({
      '/nav': () => jsonResponse(latestNav({ ...alphaNav, navDate: '2026-12-22' }, true)),
    });
    renderApp('/funds/DEMO-101');
    expect(await screen.findByText('This NAV is older than expected')).toBeVisible();
    expect(screen.getByText(/NAV for 24 Dec 2026 should have arrived/)).toBeVisible();
  });

  it('says that no NAV is available instead of showing a number', async () => {
    stubApi({
      '/nav': () => jsonResponse(latestNav(null, null)),
      '/history': () => jsonResponse(navHistory([])),
    });
    renderApp('/funds/DEMO-101');
    const message = await screen.findByText('No official NAV is available');
    expect(await screen.findByText('There is no NAV history yet')).toBeVisible();
    expect(message.closest('section')).not.toHaveTextContent('₹');
  });

  it('keeps the rest of the page when the NAV cannot be loaded', async () => {
    let works = false;
    stubApi({
      '/nav': () => jsonResponse(works ? latestNav() : {}, { status: works ? 200 : 404 }),
    });
    renderApp('/funds/DEMO-101');
    await screen.findByRole('alert');
    expect(await screen.findByRole('table')).toBeVisible();
    works = true;
    await userEvent.click(screen.getByRole('button', { name: 'Try again' }));
    expect(await screen.findByText('₹31.4000', { selector: 'p' })).toBeVisible();
  });

  it('explains an unknown scheme code', async () => {
    const detail = 'No fund with the scheme code 1 is available.';
    stubApi({ '/funds/1': () => jsonResponse({ detail }, { status: 404 }) });
    renderApp('/funds/1');
    expect(await screen.findByText(detail)).toBeVisible();
    expect(screen.getByRole('link', { name: 'Explore mutual funds' })).toBeVisible();
  });

  it('opens from the explorer', async () => {
    stubApi();
    const router = renderApp('/funds');
    await userEvent.click(await screen.findByRole('link', { name: 'Demo Alpha Large Cap Fund' }));
    expect(router.state.location.pathname).toBe('/funds/DEMO-101');
  });
});
