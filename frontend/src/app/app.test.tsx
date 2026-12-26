import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { demoBody } from '@/test/fixtures';
import { jsonResponse, renderApp, stubFetch } from '@/test/render-app';
import { AppShell } from './layout/AppShell';
import { dashboard, isActive, navGroups, referencePages } from './navigation';
import { RouteErrorPage } from './pages/ErrorPages';

// jsdom has no canvas.
vi.mock('@/components/chart/draw-chart', () => ({
  drawChart: () => ({ show: vi.fn(), remove: vi.fn() }),
}));

const menuPages = navGroups.flatMap((group) => group.items);
const heading = (name: string) => screen.findByRole('heading', { level: 1, name });

beforeEach(() => {
  vi.stubGlobal('fetch', (input: string) => Promise.resolve(jsonResponse(demoBody(input))));
});

describe('navigation', () => {
  it('has the 11 approved pages and nothing personal', () => {
    expect([dashboard, ...menuPages].map((page) => page.label)).toEqual([
      'Dashboard',
      'Indicative NAV Tracker',
      'iNAV Accuracy',
      'Explore Mutual Funds',
      'Historical Performance',
      'Fund Holdings',
      'Risk & Analytics',
      'Fund Comparison',
      'Stock Overlap',
      'Market Overview',
      'Sector Analysis',
    ]);
  });

  const planned = [...menuPages, ...referencePages].filter(
    (page) =>
      ![
        '/funds',
        '/inav',
        '/performance',
        '/compare',
        '/overlap',
        '/market',
        '/sectors',
        '/risk',
        '/accuracy',
      ].includes(page.to),
  );
  it.each(planned)('opens $to', async ({ to, label }) => {
    renderApp(to);
    await heading(label);
    await waitFor(() => expect(document.title).toBe(`${label} | FundPulse`));
    expect(screen.getByText('This page is not built yet')).toBeVisible();
  });

  it('matches whole path segments only', () => {
    expect(isActive('/funds/123456', '/funds')).toBe(true);
    expect(isActive('/fundsearch', '/funds')).toBe(false);
    expect(isActive('/funds', '/')).toBe(false);
  });

  it('opens a header menu, follows a link and moves focus to the new heading', async () => {
    renderApp();
    const button = screen.getByRole('button', { name: 'Compare' });
    await userEvent.click(button);
    expect(button).toHaveAttribute('aria-expanded', 'true');
    const panel = document.getElementById(button.getAttribute('aria-controls')!)!;
    await userEvent.click(within(panel).getByRole('link', { name: /Stock Overlap/ }));
    expect(await heading('Stock Overlap')).toHaveFocus();
    expect(screen.getByRole('button', { name: 'Compare' })).toHaveAttribute(
      'aria-expanded',
      'false',
    );
  });

  it('closes a menu with Escape and returns focus to its button', async () => {
    renderApp();
    const button = screen.getByRole('button', { name: 'Funds' });
    button.focus();
    await userEvent.keyboard('{Enter}');
    await userEvent.tab();
    await userEvent.keyboard('{Escape}');
    expect(button).toHaveAttribute('aria-expanded', 'false');
    expect(button).toHaveFocus();
  });

  it('puts the search text in the address', async () => {
    const router = renderApp();
    await userEvent.type(screen.getByRole('searchbox'), ' small & mid {Enter}');
    await heading('Explore Mutual Funds');
    expect(router.state.location.search).toBe('?q=small+%26+mid');
    expect(screen.getByRole('searchbox', { name: /scheme code/ })).toHaveValue('small & mid');
  });
});

describe('error pages', () => {
  it('explains an unknown address', async () => {
    renderApp('/portfolio');
    await heading('Page not found');
  });

  it('keeps the header when a page fails', async () => {
    vi.spyOn(console, 'error').mockImplementation(() => {});
    const Broken = () => {
      throw new Error('Test fault');
    };
    renderApp('/', [
      {
        element: <AppShell />,
        children: [
          { errorElement: <RouteErrorPage />, children: [{ index: true, Component: Broken }] },
        ],
      },
    ]);
    await heading('This page could not be shown');
    expect(screen.getByRole('banner')).toBeVisible();
  });
});

describe('header', () => {
  it('shows the demo label, session and price time from the API', async () => {
    vi.setSystemTime(new Date('2026-12-24T09:06:00Z'));
    try {
      renderApp();
      expect(await screen.findByText('Demo data, not real funds')).toBeVisible();
      expect(
        screen.getByText('Market open. Prices to 14:20 IST, delayed by at least 15 min'),
      ).toBeVisible();
    } finally {
      vi.useRealTimers();
    }
  });

  it('says so when the status cannot be read, and the page still works', async () => {
    stubFetch(() => jsonResponse({}, { status: 404 }));
    renderApp();
    expect(await screen.findByText('Market status is not available')).toBeVisible();
    expect(screen.queryByText('Demo data, not real funds')).not.toBeInTheDocument();
    await heading('Mutual funds at a glance');
  });

  it('switches the theme and remembers it', async () => {
    renderApp();
    await userEvent.click(screen.getByRole('button', { name: 'Switch to the dark theme' }));
    expect(document.documentElement.dataset.theme).toBe('dark');
    expect(localStorage.getItem('fundpulse-theme')).toBe('dark');
    expect(screen.getByRole('button', { name: 'Switch to the light theme' })).toBeVisible();
  });
});

describe('offline', () => {
  it('shows a notice until the connection returns', async () => {
    const online = vi.spyOn(navigator, 'onLine', 'get').mockReturnValue(false);
    renderApp();
    expect(await screen.findByText('You are offline')).toBeVisible();
    online.mockReturnValue(true);
    window.dispatchEvent(new Event('online'));
    await waitFor(() => expect(screen.queryByText('You are offline')).not.toBeInTheDocument());
  });
});
