import clsx from 'clsx';
import { LogOut } from 'lucide-react';
import { useEffect, useRef } from 'react';
import { Link, NavLink, Outlet, ScrollRestoration, useLocation } from 'react-router';
import { Brand } from '@/components/Brand';
import { Button } from '@/components/Button';
import { Card } from '@/components/Card';
import { PageContainer } from '@/components/Page';
import { ErrorState } from '@/components/PanelState';
import { LoadingState } from '@/components/Skeleton';
import { ThemeSwitch } from '@/components/ThemeSwitch';
import type { Account } from './admin-data';
import { failureText } from './describe-operations';
import { SignInForm } from './SignInForm';
import { useSession, useSignOut } from './use-admin';

const pages = [
  { to: '/admin', label: 'Overview' },
  { to: '/admin/jobs', label: 'Jobs' },
  { to: '/admin/rejected-data', label: 'Rejected data' },
  { to: '/admin/providers', label: 'Data sources' },
  { to: '/admin/audit-log', label: 'Audit log' },
];

/** The operators' area. The server checks every request, so hiding a page here is only for clarity. */
export function AdminShell() {
  const { data: account, error, refetch } = useSession();
  const main = useRef<HTMLElement>(null);
  const { pathname } = useLocation();
  const previousPath = useRef(pathname);
  useEffect(() => {
    if (previousPath.current === pathname) return;
    previousPath.current = pathname;
    main.current?.querySelector('h1')?.focus({ preventScroll: true });
  }, [pathname]);

  return (
    // The header here scrolls away, so table headings stop at the top of the window.
    <div className="[--shell-top:0px]">
      <meta name="robots" content="noindex, nofollow" />
      <a
        href="#main"
        className="absolute top-2 left-4 z-20 rounded-full bg-action px-5 py-2.5 font-bold text-on-action not-focus:sr-only"
      >
        Skip to main content
      </a>
      <header className="border-b border-line bg-card">
        <div className="shell">
          <div className="flex min-h-18 flex-wrap items-center gap-x-4 gap-y-2 py-2">
            <Link to="/" aria-label="FundPulse, public site" className="rounded-item">
              <Brand />
            </Link>
            <span className="rounded-full bg-chip px-3 py-1 text-note font-semibold text-muted">
              Operations
            </span>
            <div className="ml-auto flex flex-wrap items-center gap-3">
              {account && <AccountMenu account={account} />}
              <ThemeSwitch />
            </div>
          </div>
          {account && <AdminNav />}
        </div>
      </header>
      <main
        id="main"
        ref={main}
        tabIndex={-1}
        className="shell min-h-[60vh] pt-4 pb-12 outline-none"
      >
        {account ? (
          <Outlet context={account} />
        ) : account === null ? (
          <SignInForm />
        ) : (
          <PageContainer title="Operations">
            <Card>
              {error ? (
                <ErrorState error={error} onRetry={() => void refetch()} />
              ) : (
                <LoadingState label="session" />
              )}
            </Card>
          </PageContainer>
        )}
      </main>
      <ScrollRestoration />
    </div>
  );
}

function AccountMenu({ account }: { account: Account }) {
  const signOut = useSignOut();
  return (
    <>
      <p className="text-note text-muted">
        <span className="font-semibold text-ink">{account.username}</span>{' '}
        {account.role === 'OPERATOR' ? 'Operator' : 'Viewer, read only'}
      </p>
      <Button
        variant="secondary"
        icon={LogOut}
        disabled={signOut.isPending}
        onClick={() => signOut.mutate()}
      >
        Sign out
      </Button>
      {signOut.isError && (
        <p role="alert" className="text-note font-semibold text-loss">
          You are still signed in. {failureText(signOut.error)}
        </p>
      )}
    </>
  );
}

function AdminNav() {
  return (
    <nav aria-label="Operations">
      <ul className="flex flex-wrap gap-x-1">
        {pages.map(({ to, label }) => (
          <li key={to}>
            <NavLink
              to={to}
              end
              className={({ isActive }) =>
                clsx(
                  'inline-flex min-h-11 items-center border-b-3 px-3 font-semibold whitespace-nowrap',
                  isActive ? 'border-action' : 'border-transparent text-muted hover:text-ink',
                )
              }
            >
              {label}
            </NavLink>
          </li>
        ))}
      </ul>
    </nav>
  );
}
