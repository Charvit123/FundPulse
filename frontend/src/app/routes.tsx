import type { ComponentType } from 'react';
import type { RouteObject } from 'react-router';
import { designSystemEnabled } from '@/lib/env';
import { AppShell } from './layout/AppShell';
import { navGroups, referencePages } from './navigation';
import { RouteErrorPage } from './pages/ErrorPages';
import { HomePage } from './pages/HomePage';
import { NotFoundPage } from './pages/NotFoundPage';
import { PlannedPage } from './pages/PlannedPage';

type MenuPage = ComponentType<{ title: string; purpose: string }>;

/**
 * Pages that are built. Every other page in the menu says that it is not built yet.
 * Each one is loaded when it is opened, so that the dashboard does not wait for the code of the others.
 */
const builtPages: Partial<Record<string, () => Promise<MenuPage>>> = {
  '/funds': async () => (await import('@/features/funds/FundExplorerPage')).FundExplorerPage,
  '/inav': async () => (await import('@/features/indicative-nav/TrackerPage')).TrackerPage,
  '/performance': async () =>
    (await import('@/features/performance/PerformancePage')).PerformancePage,
  '/compare': async () => (await import('@/features/comparison/ComparisonPage')).ComparisonPage,
  '/overlap': async () => (await import('@/features/overlap/OverlapPage')).OverlapPage,
  '/market': async () => (await import('@/features/market-overview/MarketPage')).MarketPage,
  '/sectors': async () => (await import('@/features/sectors/SectorsPage')).SectorsPage,
  '/accuracy': async () => (await import('@/features/accuracy/AccuracyPage')).AccuracyPage,
  '/methodology': async () =>
    (await import('@/features/reference/MethodologyPage')).MethodologyPage,
  '/data-sources': async () =>
    (await import('@/features/reference/DataSourcesPage')).DataSourcesPage,
  '/disclaimer': async () => (await import('@/features/reference/DisclaimerPage')).DisclaimerPage,
  '/privacy': async () => (await import('@/features/reference/PrivacyPage')).PrivacyPage,
  '/risk': async () => (await import('@/features/risk/RiskPage')).RiskPage,
};

const menuRoutes: RouteObject[] = [
  ...navGroups.flatMap((group) => group.items),
  ...referencePages,
].map(({ to, label, purpose }) => {
  const load = builtPages[to];
  const show = (Page: MenuPage) => <Page key={to} title={label} purpose={purpose} />;
  return load
    ? { path: to, lazy: async () => ({ element: show(await load()) }) }
    : { path: to, element: show(PlannedPage) };
});

const designSystemRoute: RouteObject = {
  path: '/design-system',
  lazy: async () => ({ Component: (await import('./pages/DesignSystemPage')).DesignSystemPage }),
};

/** For operators. It has its own layout, asks for a sign-in, and no public page links to it. */
const adminRoute: RouteObject = {
  path: '/admin',
  hydrateFallbackElement: <></>,
  errorElement: <RouteErrorPage />,
  lazy: async () => ({ Component: (await import('@/features/admin/AdminShell')).AdminShell }),
  children: [
    {
      index: true,
      lazy: async () => ({
        Component: (await import('@/features/admin/OverviewPage')).OverviewPage,
      }),
    },
    {
      path: 'jobs',
      lazy: async () => ({ Component: (await import('@/features/admin/JobsPage')).JobsPage }),
    },
    {
      path: 'rejected-data',
      lazy: async () => ({
        Component: (await import('@/features/admin/RejectedDataPage')).RejectedDataPage,
      }),
    },
    {
      path: 'providers',
      lazy: async () => ({
        Component: (await import('@/features/admin/ProvidersPage')).ProvidersPage,
      }),
    },
    {
      path: 'audit-log',
      lazy: async () => ({
        Component: (await import('@/features/admin/AuditLogPage')).AuditLogPage,
      }),
    },
    { path: '*', element: <NotFoundPage /> },
  ],
};

export const routes: RouteObject[] = [
  adminRoute,
  {
    element: <AppShell />,
    // Shown while a lazily loaded first page arrives.
    hydrateFallbackElement: <></>,
    children: [
      {
        // Without a path of its own, so that the shell stays when a page fails.
        errorElement: <RouteErrorPage />,
        children: [
          { index: true, element: <HomePage /> },
          ...menuRoutes,
          {
            path: '/funds/:schemeCode',
            lazy: async () => ({ Component: (await import('./pages/FundPage')).FundPage }),
            children: [
              {
                index: true,
                lazy: async () => ({
                  Component: (await import('./pages/FundOverview')).FundOverview,
                }),
              },
              {
                path: 'estimate',
                lazy: async () => ({
                  Component: (await import('./pages/FundEstimate')).FundEstimate,
                }),
              },
              {
                path: 'performance',
                lazy: async () => ({
                  Component: (await import('./pages/FundPerformance')).FundPerformance,
                }),
              },
              {
                path: 'holdings',
                lazy: async () => ({
                  Component: (await import('./pages/FundHoldings')).FundHoldings,
                }),
              },
              {
                path: 'sectors',
                lazy: async () => ({
                  Component: (await import('./pages/FundSectors')).FundSectors,
                }),
              },
              {
                path: 'risk',
                lazy: async () => ({ Component: (await import('./pages/FundRisk')).FundRisk }),
              },
            ],
          },
          ...(designSystemEnabled ? [designSystemRoute] : []),
          { path: '*', element: <NotFoundPage /> },
        ],
      },
    ],
  },
];
