import type { RouteObject } from 'react-router';
import { designSystemEnabled } from '@/lib/env';
import { AppShell } from './layout/AppShell';
import { navGroups, referencePages } from './navigation';
import { RouteErrorPage } from './pages/ErrorPages';
import { HomePage } from './pages/HomePage';
import { NotFoundPage } from './pages/NotFoundPage';
import { PlannedPage } from './pages/PlannedPage';

/** Replace an entry with its real page when that module is built. */
const plannedRoutes: RouteObject[] = [
  ...navGroups.flatMap((group) => group.items),
  ...referencePages,
].map(({ to, label, purpose }) => ({
  path: to,
  element: <PlannedPage key={to} title={label} purpose={purpose} />,
}));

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
          ...plannedRoutes,
          ...(designSystemEnabled ? [designSystemRoute] : []),
          { path: '*', element: <NotFoundPage /> },
        ],
      },
    ],
  },
];
