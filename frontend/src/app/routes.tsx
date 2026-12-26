import type { ComponentType } from 'react';
import type { RouteObject } from 'react-router';
import { ComparisonPage } from '@/features/comparison/ComparisonPage';
import { FundExplorerPage } from '@/features/funds/FundExplorerPage';
import { TrackerPage } from '@/features/indicative-nav/TrackerPage';
import { OverlapPage } from '@/features/overlap/OverlapPage';
import { PerformancePage } from '@/features/performance/PerformancePage';
import { RiskPage } from '@/features/risk/RiskPage';
import { SectorsPage } from '@/features/sectors/SectorsPage';
import { designSystemEnabled } from '@/lib/env';
import { AppShell } from './layout/AppShell';
import { navGroups, referencePages } from './navigation';
import { RouteErrorPage } from './pages/ErrorPages';
import { FundEstimate } from './pages/FundEstimate';
import { FundHoldings } from './pages/FundHoldings';
import { FundOverview } from './pages/FundOverview';
import { FundPage } from './pages/FundPage';
import { FundPerformance } from './pages/FundPerformance';
import { FundRisk } from './pages/FundRisk';
import { FundSectors } from './pages/FundSectors';
import { HomePage } from './pages/HomePage';
import { NotFoundPage } from './pages/NotFoundPage';
import { PlannedPage } from './pages/PlannedPage';

/** Pages that are built. Every other page in the menu says that it is not built yet. */
const builtPages: Partial<Record<string, ComponentType<{ title: string; purpose: string }>>> = {
  '/funds': FundExplorerPage,
  '/inav': TrackerPage,
  '/performance': PerformancePage,
  '/compare': ComparisonPage,
  '/overlap': OverlapPage,
  '/sectors': SectorsPage,
  '/risk': RiskPage,
};

const menuRoutes: RouteObject[] = [
  ...navGroups.flatMap((group) => group.items),
  ...referencePages,
].map(({ to, label, purpose }) => {
  const Page = builtPages[to] ?? PlannedPage;
  return { path: to, element: <Page key={to} title={label} purpose={purpose} /> };
});

const designSystemRoute: RouteObject = {
  path: '/design-system',
  lazy: async () => ({ Component: (await import('./pages/DesignSystemPage')).DesignSystemPage }),
};

export const routes: RouteObject[] = [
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
            element: <FundPage />,
            children: [
              { index: true, element: <FundOverview /> },
              { path: 'estimate', element: <FundEstimate /> },
              { path: 'performance', element: <FundPerformance /> },
              { path: 'holdings', element: <FundHoldings /> },
              { path: 'sectors', element: <FundSectors /> },
              { path: 'risk', element: <FundRisk /> },
            ],
          },
          ...(designSystemEnabled ? [designSystemRoute] : []),
          { path: '*', element: <NotFoundPage /> },
        ],
      },
    ],
  },
];
