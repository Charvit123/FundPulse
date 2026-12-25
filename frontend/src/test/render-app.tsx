import { QueryClientProvider } from '@tanstack/react-query';
import { render } from '@testing-library/react';
import { createMemoryRouter, RouterProvider, type RouteObject } from 'react-router';
import { vi } from 'vitest';
import { routes } from '@/app/routes';
import { createQueryClient } from '@/lib/query-client';

/** A test fixture in the shape of GET /api/v1/market-data/status. The values are invented. */
export const demoStatus = {
  demo: true,
  source: 'Simulated prices',
  attribution: 'Simulated',
  delayMinutes: 15,
  status: 'DELAYED',
  unavailableReason: null,
  message: 'Simulated data, not real market prices.',
  marketOpen: true,
  pricesAsOf: '2026-12-24T08:50:00Z',
  receivedAt: '2026-12-24T09:05:00Z',
};

export function jsonResponse(body: unknown, init?: ResponseInit): Response {
  return new Response(JSON.stringify(body), {
    headers: { 'Content-Type': 'application/json' },
    ...init,
  });
}

export function stubFetch(answer: () => Response | Promise<Response>) {
  const fetchMock = vi.fn<typeof fetch>(() => Promise.resolve(answer()));
  vi.stubGlobal('fetch', fetchMock);
  return fetchMock;
}

/** Renders the real routes and shell at an address. */
export function renderApp(path = '/', appRoutes: RouteObject[] = routes) {
  const router = createMemoryRouter(appRoutes, { initialEntries: [path] });
  render(
    <QueryClientProvider client={createQueryClient()}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  );
  return router;
}
