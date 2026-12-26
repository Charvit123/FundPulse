import { useEffect, useRef, type ReactNode } from 'react';
import { Outlet, ScrollRestoration, useLocation, useNavigation } from 'react-router';
import { Notice } from '@/components/Notice';
import { useOnline } from '@/lib/use-online';
import { Footer } from './Footer';
import { Header } from './Header';
import { MobileNav } from './MobileNav';

export function AppShell({ children = <Outlet /> }: { children?: ReactNode }) {
  const main = useRef<HTMLElement>(null);
  const { pathname } = useLocation();
  const previousPath = useRef(pathname);
  const online = useOnline();
  const isLoadingPage = useNavigation().state === 'loading';

  // A page change is silent for screen readers, so the new heading receives focus.
  useEffect(() => {
    if (previousPath.current === pathname) return;
    previousPath.current = pathname;
    main.current?.querySelector('h1')?.focus({ preventScroll: true });
  }, [pathname]);

  return (
    <>
      <div className="sky" aria-hidden>
        <i />
        <i />
      </div>
      <a
        href="#main"
        className="absolute top-2 left-4 z-20 rounded-full bg-action px-5 py-2.5 font-bold text-on-action not-focus:sr-only"
      >
        Skip to main content
      </a>
      {isLoadingPage && (
        <div role="status" className="loading-delay fixed inset-x-0 top-0 z-30 h-1 bg-gold">
          <span className="sr-only">Loading the page</span>
        </div>
      )}
      <Header />
      <main id="main" ref={main} tabIndex={-1} className="shell min-h-[60vh] outline-none">
        {!online && (
          <div className="mt-3">
            <Notice title="You are offline" tone="warning" live>
              Data already on the page stays as it was at the time shown beside it.
            </Notice>
          </div>
        )}
        {children}
      </main>
      <Footer />
      <MobileNav />
      <ScrollRestoration />
    </>
  );
}
